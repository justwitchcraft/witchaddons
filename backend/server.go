package main

import (
	"context"
	"crypto/subtle"
	"encoding/json"
	"errors"
	"log"
	"net/http"
	"strings"
	"time"
)

const (
	maxBodyBytes = 16 << 10
	maxBulkUUIDs = 200
)

type Server struct {
	store       *Store
	mojang      *MojangVerifier
	adminToken  string
	trustProxy  bool
	readLimit   *RateLimiter
	syncLimit   *RateLimiter
	mojangCheck func(ctx context.Context, username, serverID string) (string, string, error)
}

func NewServer(store *Store, mojang *MojangVerifier, adminToken string, trustProxy bool) *Server {
	s := &Server{
		store:      store,
		mojang:     mojang,
		adminToken: adminToken,
		trustProxy: trustProxy,
		readLimit:  NewRateLimiter(240, 60),
		syncLimit:  NewRateLimiter(10, 5),
	}
	s.mojangCheck = mojang.Verify
	return s
}

func (s *Server) Routes() http.Handler {
	mux := http.NewServeMux()
	mux.HandleFunc("GET /healthz", func(w http.ResponseWriter, r *http.Request) {
		writeJSON(w, http.StatusOK, map[string]string{"status": "ok"})
	})
	mux.HandleFunc("GET /api/user/{uuid}", s.limited(s.readLimit, s.handleGetUser))
	mux.HandleFunc("POST /api/users/bulk", s.limited(s.readLimit, s.handleBulk))
	mux.HandleFunc("GET /api/users/cosmetics", s.limited(s.readLimit, s.handleAll))
	mux.HandleFunc("POST /api/user/sync", s.limited(s.syncLimit, s.handleSync))

	mux.HandleFunc("PUT /api/admin/user/{uuid}/cosmetics", s.admin(s.handleAdminSetCosmetics))
	mux.HandleFunc("DELETE /api/admin/user/{uuid}", s.admin(s.handleAdminDelete))
	return logRequests(mux)
}

// ---------------------------------------------------------------------------- public

// GET /api/user/{uuid} -> profile, or 404 when the player has none.
func (s *Server) handleGetUser(w http.ResponseWriter, r *http.Request) {
	id, err := normalizeUUID(r.PathValue("uuid"))
	if err != nil {
		writeError(w, http.StatusBadRequest, "invalid uuid")
		return
	}
	p, ok := s.store.Get(id)
	if !ok {
		writeError(w, http.StatusNotFound, "not found")
		return
	}
	writeJSON(w, http.StatusOK, p)
}

// POST /api/users/bulk {"uuids": [...]} -> {"<uuid>": profile, ...} for the players that have one.
func (s *Server) handleBulk(w http.ResponseWriter, r *http.Request) {
	var body struct {
		UUIDs []string `json:"uuids"`
	}
	if err := decodeJSON(w, r, &body); err != nil {
		writeError(w, http.StatusBadRequest, "invalid body")
		return
	}
	if len(body.UUIDs) > maxBulkUUIDs {
		body.UUIDs = body.UUIDs[:maxBulkUUIDs]
	}
	ids := make([]string, 0, len(body.UUIDs))
	for _, raw := range body.UUIDs {
		if id, err := normalizeUUID(raw); err == nil {
			ids = append(ids, id)
		}
	}
	writeJSON(w, http.StatusOK, s.store.GetMany(ids))
}

// GET /api/users/cosmetics -> every stored profile, keyed by uuid.
func (s *Server) handleAll(w http.ResponseWriter, r *http.Request) {
	w.Header().Set("Cache-Control", "public, max-age=30")
	writeJSON(w, http.StatusOK, s.store.All())
}

// POST /api/user/sync: profile + serverId. The player must have called Mojang's join endpoint with
// that serverId first; we confirm it with hasJoined, so only the account owner can change a profile.
func (s *Server) handleSync(w http.ResponseWriter, r *http.Request) {
	var req SyncRequest
	if err := decodeJSON(w, r, &req); err != nil {
		writeError(w, http.StatusBadRequest, "invalid body")
		return
	}
	claimed, err := normalizeUUID(req.UUID)
	if err != nil {
		writeError(w, http.StatusBadRequest, "invalid uuid")
		return
	}
	if !usernameRe.MatchString(req.Username) {
		writeError(w, http.StatusBadRequest, "invalid username")
		return
	}
	if !serverIDRe.MatchString(req.ServerID) {
		writeError(w, http.StatusBadRequest, "invalid serverId")
		return
	}

	ctx, cancel := context.WithTimeout(r.Context(), 12*time.Second)
	defer cancel()
	verified, name, err := s.mojangCheck(ctx, req.Username, req.ServerID)
	if errors.Is(err, errNotJoined) {
		writeError(w, http.StatusUnauthorized, "session not verified")
		return
	}
	if err != nil {
		log.Printf("mojang verification error: %v", err)
		writeError(w, http.StatusBadGateway, "could not reach Mojang")
		return
	}
	if verified != claimed {
		writeError(w, http.StatusUnauthorized, "uuid does not match session")
		return
	}

	nick := sanitizeNick(req.CustomNick)
	if nick == "" {
		nick = name
	}
	profile, err := s.store.Update(claimed, func(p Profile, exists bool) Profile {
		cosmetics := p.Cosmetics // cosmetics are granted by admins only; the client cannot add any
		if cosmetics == nil {
			cosmetics = []string{}
		}
		return Profile{
			UUID:         claimed,
			Username:     name,
			CustomNick:   nick,
			ColorStart:   sanitizeColor(req.ColorStart),
			ColorEnd:     sanitizeColor(req.ColorEnd),
			IsBold:       req.IsBold,
			IsItalic:     req.IsItalic,
			VisualHeight: sanitizeHeight(req.VisualHeight),
			Cosmetics:    cosmetics,
			UpdatedAt:    time.Now().Unix(),
		}
	})
	if err != nil {
		log.Printf("store error: %v", err)
		writeError(w, http.StatusInternalServerError, "could not save profile")
		return
	}
	writeJSON(w, http.StatusOK, map[string]any{"success": true, "profile": profile})
}

// ---------------------------------------------------------------------------- admin

// PUT /api/admin/user/{uuid}/cosmetics {"cosmetics": ["cape", ...]}
func (s *Server) handleAdminSetCosmetics(w http.ResponseWriter, r *http.Request) {
	id, err := normalizeUUID(r.PathValue("uuid"))
	if err != nil {
		writeError(w, http.StatusBadRequest, "invalid uuid")
		return
	}
	var body struct {
		Cosmetics []string `json:"cosmetics"`
	}
	if err := decodeJSON(w, r, &body); err != nil {
		writeError(w, http.StatusBadRequest, "invalid body")
		return
	}
	profile, err := s.store.Update(id, func(p Profile, exists bool) Profile {
		if !exists {
			p = Profile{UUID: id, ColorStart: defaultColor, ColorEnd: defaultColor, VisualHeight: 1.0}
		}
		p.Cosmetics = sanitizeCosmetics(body.Cosmetics)
		p.UpdatedAt = time.Now().Unix()
		return p
	})
	if err != nil {
		writeError(w, http.StatusInternalServerError, "could not save profile")
		return
	}
	writeJSON(w, http.StatusOK, profile)
}

// DELETE /api/admin/user/{uuid}
func (s *Server) handleAdminDelete(w http.ResponseWriter, r *http.Request) {
	id, err := normalizeUUID(r.PathValue("uuid"))
	if err != nil {
		writeError(w, http.StatusBadRequest, "invalid uuid")
		return
	}
	deleted, err := s.store.Delete(id)
	if err != nil {
		writeError(w, http.StatusInternalServerError, "could not delete profile")
		return
	}
	if !deleted {
		writeError(w, http.StatusNotFound, "not found")
		return
	}
	writeJSON(w, http.StatusOK, map[string]bool{"deleted": true})
}

// ---------------------------------------------------------------------------- middleware & helpers

func (s *Server) limited(limiter *RateLimiter, next http.HandlerFunc) http.HandlerFunc {
	return func(w http.ResponseWriter, r *http.Request) {
		if !limiter.Allow(clientIP(r, s.trustProxy)) {
			writeError(w, http.StatusTooManyRequests, "too many requests")
			return
		}
		next(w, r)
	}
}

func (s *Server) admin(next http.HandlerFunc) http.HandlerFunc {
	return func(w http.ResponseWriter, r *http.Request) {
		if s.adminToken == "" {
			writeError(w, http.StatusNotFound, "not found")
			return
		}
		token := strings.TrimPrefix(r.Header.Get("Authorization"), "Bearer ")
		if subtle.ConstantTimeCompare([]byte(token), []byte(s.adminToken)) != 1 {
			writeError(w, http.StatusUnauthorized, "unauthorized")
			return
		}
		next(w, r)
	}
}

func decodeJSON(w http.ResponseWriter, r *http.Request, v any) error {
	r.Body = http.MaxBytesReader(w, r.Body, maxBodyBytes)
	dec := json.NewDecoder(r.Body)
	return dec.Decode(v)
}

func writeJSON(w http.ResponseWriter, status int, v any) {
	w.Header().Set("Content-Type", "application/json")
	w.WriteHeader(status)
	_ = json.NewEncoder(w).Encode(v)
}

func writeError(w http.ResponseWriter, status int, message string) {
	writeJSON(w, status, map[string]string{"error": message})
}

type statusRecorder struct {
	http.ResponseWriter
	status int
}

func (r *statusRecorder) WriteHeader(code int) {
	r.status = code
	r.ResponseWriter.WriteHeader(code)
}

func logRequests(next http.Handler) http.Handler {
	return http.HandlerFunc(func(w http.ResponseWriter, r *http.Request) {
		start := time.Now()
		rec := &statusRecorder{ResponseWriter: w, status: http.StatusOK}
		next.ServeHTTP(rec, r)
		log.Printf("%s %s %d %s", r.Method, r.URL.Path, rec.status, time.Since(start).Round(time.Millisecond))
	})
}
