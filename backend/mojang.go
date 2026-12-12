package main

import (
	"context"
	"encoding/json"
	"errors"
	"fmt"
	"net/http"
	"net/url"
	"sync"
	"time"
)

var errNotJoined = errors.New("session not verified")

// MojangVerifier checks that a player really owns the account they claim, using the same flow
// Minecraft servers use: the mod calls /session/minecraft/join with its access token and a random
// serverId, and the backend asks /session/minecraft/hasJoined whether that join happened.
type MojangVerifier struct {
	client  *http.Client
	baseURL string

	mu   sync.Mutex
	used map[string]time.Time // serverIds that were already accepted, to block replays
}

func NewMojangVerifier(baseURL string) *MojangVerifier {
	return &MojangVerifier{
		client:  &http.Client{Timeout: 10 * time.Second},
		baseURL: baseURL,
		used:    map[string]time.Time{},
	}
}

// Verify returns the dashed UUID of the account that joined with serverId.
func (m *MojangVerifier) Verify(ctx context.Context, username, serverID string) (string, string, error) {
	if m.seen(serverID) {
		return "", "", errNotJoined
	}
	q := url.Values{}
	q.Set("username", username)
	q.Set("serverId", serverID)
	req, err := http.NewRequestWithContext(ctx, http.MethodGet, m.baseURL+"/session/minecraft/hasJoined?"+q.Encode(), nil)
	if err != nil {
		return "", "", err
	}
	resp, err := m.client.Do(req)
	if err != nil {
		return "", "", fmt.Errorf("mojang unreachable: %w", err)
	}
	defer resp.Body.Close()

	switch resp.StatusCode {
	case http.StatusOK:
	case http.StatusNoContent:
		return "", "", errNotJoined
	default:
		return "", "", fmt.Errorf("mojang returned %d", resp.StatusCode)
	}

	var body struct {
		ID   string `json:"id"`
		Name string `json:"name"`
	}
	if err := json.NewDecoder(resp.Body).Decode(&body); err != nil {
		return "", "", fmt.Errorf("bad mojang response: %w", err)
	}
	id, err := normalizeUUID(body.ID)
	if err != nil {
		return "", "", fmt.Errorf("bad mojang uuid: %w", err)
	}
	m.markUsed(serverID)
	return id, body.Name, nil
}

func (m *MojangVerifier) seen(serverID string) bool {
	m.mu.Lock()
	defer m.mu.Unlock()
	_, ok := m.used[serverID]
	return ok
}

func (m *MojangVerifier) markUsed(serverID string) {
	m.mu.Lock()
	defer m.mu.Unlock()
	now := time.Now()
	m.used[serverID] = now
	for id, t := range m.used {
		if now.Sub(t) > 30*time.Minute {
			delete(m.used, id)
		}
	}
}
