package main

import (
	"encoding/json"
	"errors"
	"io/fs"
	"os"
	"path/filepath"
	"sync"
)

// Store keeps all profiles in memory and persists them to a JSON file.
// Writes go to a temporary file first and are then renamed over the old one.
type Store struct {
	mu       sync.RWMutex
	path     string
	profiles map[string]Profile
}

func NewStore(dataDir string) (*Store, error) {
	if err := os.MkdirAll(dataDir, 0o755); err != nil {
		return nil, err
	}
	s := &Store{path: filepath.Join(dataDir, "profiles.json"), profiles: map[string]Profile{}}
	data, err := os.ReadFile(s.path)
	if errors.Is(err, fs.ErrNotExist) {
		return s, nil
	}
	if err != nil {
		return nil, err
	}
	if len(data) > 0 {
		if err := json.Unmarshal(data, &s.profiles); err != nil {
			return nil, err
		}
	}
	return s, nil
}

func (s *Store) Get(uuid string) (Profile, bool) {
	s.mu.RLock()
	defer s.mu.RUnlock()
	p, ok := s.profiles[uuid]
	return p, ok
}

func (s *Store) GetMany(uuids []string) map[string]Profile {
	s.mu.RLock()
	defer s.mu.RUnlock()
	out := make(map[string]Profile, len(uuids))
	for _, id := range uuids {
		if p, ok := s.profiles[id]; ok {
			out[id] = p
		}
	}
	return out
}

func (s *Store) All() map[string]Profile {
	s.mu.RLock()
	defer s.mu.RUnlock()
	out := make(map[string]Profile, len(s.profiles))
	for id, p := range s.profiles {
		out[id] = p
	}
	return out
}

// Update applies fn to the stored profile (zero value if missing) and saves the result.
func (s *Store) Update(uuid string, fn func(p Profile, exists bool) Profile) (Profile, error) {
	s.mu.Lock()
	defer s.mu.Unlock()
	current, exists := s.profiles[uuid]
	updated := fn(current, exists)
	s.profiles[uuid] = updated
	if err := s.saveLocked(); err != nil {
		if exists {
			s.profiles[uuid] = current
		} else {
			delete(s.profiles, uuid)
		}
		return Profile{}, err
	}
	return updated, nil
}

func (s *Store) Delete(uuid string) (bool, error) {
	s.mu.Lock()
	defer s.mu.Unlock()
	current, exists := s.profiles[uuid]
	if !exists {
		return false, nil
	}
	delete(s.profiles, uuid)
	if err := s.saveLocked(); err != nil {
		s.profiles[uuid] = current
		return false, err
	}
	return true, nil
}

func (s *Store) saveLocked() error {
	data, err := json.MarshalIndent(s.profiles, "", "  ")
	if err != nil {
		return err
	}
	tmp := s.path + ".tmp"
	if err := os.WriteFile(tmp, data, 0o644); err != nil {
		return err
	}
	return os.Rename(tmp, s.path)
}
