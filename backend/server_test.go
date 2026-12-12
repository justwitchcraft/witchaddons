package main

import (
	"bytes"
	"context"
	"encoding/json"
	"net/http"
	"net/http/httptest"
	"testing"
)

const testUUID = "0f4b2c1e-9a3d-4e5f-8b7a-112233445566"

func newTestServer(t *testing.T) (*Server, http.Handler) {
	t.Helper()
	store, err := NewStore(t.TempDir())
	if err != nil {
		t.Fatal(err)
	}
	s := NewServer(store, NewMojangVerifier("http://invalid"), "secret", false)
	s.mojangCheck = func(ctx context.Context, username, serverID string) (string, string, error) {
		if serverID != "abc123" {
			return "", "", errNotJoined
		}
		return testUUID, "RealName", nil
	}
	return s, s.Routes()
}

func do(t *testing.T, h http.Handler, method, path string, body any, headers map[string]string) *httptest.ResponseRecorder {
	t.Helper()
	var buf bytes.Buffer
	if body != nil {
		_ = json.NewEncoder(&buf).Encode(body)
	}
	req := httptest.NewRequest(method, path, &buf)
	req.Header.Set("Content-Type", "application/json")
	for k, v := range headers {
		req.Header.Set(k, v)
	}
	rec := httptest.NewRecorder()
	h.ServeHTTP(rec, req)
	return rec
}

func syncBody(serverID string) map[string]any {
	return map[string]any{
		"uuid": testUUID, "username": "RealName", "customNick": "§cWitch\u0000y", "colorStart": "#ff5555",
		"colorEnd": "nothex", "isBold": true, "isItalic": false, "visualHeight": 9.0,
		"cosmetics": []string{"free_cape"}, "serverId": serverID,
	}
}

func TestSyncAndFetch(t *testing.T) {
	_, h := newTestServer(t)

	if rec := do(t, h, "GET", "/api/user/"+testUUID, nil, nil); rec.Code != http.StatusNotFound {
		t.Fatalf("missing profile: want 404, got %d", rec.Code)
	}
	if rec := do(t, h, "POST", "/api/user/sync", syncBody("not hex!"), nil); rec.Code != http.StatusBadRequest {
		t.Fatalf("bad serverId: want 400, got %d", rec.Code)
	}
	if rec := do(t, h, "POST", "/api/user/sync", syncBody("deadbeef"), nil); rec.Code != http.StatusUnauthorized {
		t.Fatalf("bad session: want 401, got %d", rec.Code)
	}
	if rec := do(t, h, "POST", "/api/user/sync", syncBody("abc123"), nil); rec.Code != http.StatusOK {
		t.Fatalf("sync: want 200, got %d: %s", rec.Code, rec.Body)
	}

	rec := do(t, h, "GET", "/api/user/"+testUUID, nil, nil)
	if rec.Code != http.StatusOK {
		t.Fatalf("get: want 200, got %d", rec.Code)
	}
	var p Profile
	_ = json.Unmarshal(rec.Body.Bytes(), &p)
	if p.CustomNick != "cWitchy" || p.ColorStart != "#FF5555" || p.ColorEnd != "#FFFFFF" || p.VisualHeight != 2.0 {
		t.Fatalf("sanitizing failed: %+v", p)
	}
	if len(p.Cosmetics) != 0 {
		t.Fatalf("client must not grant itself cosmetics: %+v", p.Cosmetics)
	}

	// bulk accepts undashed uuids and returns dashed keys
	rec = do(t, h, "POST", "/api/users/bulk", map[string]any{"uuids": []string{"0f4b2c1e9a3d4e5f8b7a112233445566", "bogus"}}, nil)
	var bulk map[string]Profile
	_ = json.Unmarshal(rec.Body.Bytes(), &bulk)
	if _, ok := bulk[testUUID]; !ok || len(bulk) != 1 {
		t.Fatalf("bulk: %s", rec.Body)
	}

	rec = do(t, h, "GET", "/api/users/cosmetics", nil, nil)
	var all map[string]Profile
	_ = json.Unmarshal(rec.Body.Bytes(), &all)
	if len(all) != 1 {
		t.Fatalf("all: %s", rec.Body)
	}
}

func TestUUIDMismatchRejected(t *testing.T) {
	_, h := newTestServer(t)
	body := syncBody("abc123")
	body["uuid"] = "11111111-2222-3333-4444-555555555555"
	if rec := do(t, h, "POST", "/api/user/sync", body, nil); rec.Code != http.StatusUnauthorized {
		t.Fatalf("want 401, got %d", rec.Code)
	}
}

func TestAdminCosmetics(t *testing.T) {
	_, h := newTestServer(t)
	path := "/api/admin/user/" + testUUID + "/cosmetics"
	if rec := do(t, h, "PUT", path, map[string]any{"cosmetics": []string{"cape"}}, nil); rec.Code != http.StatusUnauthorized {
		t.Fatalf("no token: want 401, got %d", rec.Code)
	}
	auth := map[string]string{"Authorization": "Bearer secret"}
	if rec := do(t, h, "PUT", path, map[string]any{"cosmetics": []string{"Cape", "cape", "bad id!"}}, auth); rec.Code != http.StatusOK {
		t.Fatalf("admin set: want 200, got %d", rec.Code)
	}
	// a later sync keeps admin-granted cosmetics
	do(t, h, "POST", "/api/user/sync", syncBody("abc123"), nil)
	rec := do(t, h, "GET", "/api/user/"+testUUID, nil, nil)
	var p Profile
	_ = json.Unmarshal(rec.Body.Bytes(), &p)
	if len(p.Cosmetics) != 1 || p.Cosmetics[0] != "cape" {
		t.Fatalf("cosmetics: %+v", p.Cosmetics)
	}
	if rec := do(t, h, "DELETE", "/api/admin/user/"+testUUID, nil, auth); rec.Code != http.StatusOK {
		t.Fatalf("delete: want 200, got %d", rec.Code)
	}
}

func TestPersistence(t *testing.T) {
	dir := t.TempDir()
	store, _ := NewStore(dir)
	_, _ = store.Update(testUUID, func(p Profile, exists bool) Profile {
		return Profile{UUID: testUUID, Username: "A", VisualHeight: 1}
	})
	reopened, err := NewStore(dir)
	if err != nil {
		t.Fatal(err)
	}
	if _, ok := reopened.Get(testUUID); !ok {
		t.Fatal("profile was not persisted")
	}
}
