package main

import (
	"errors"
	"math"
	"regexp"
	"strings"
	"unicode"
	"unicode/utf8"
)

// Profile is the cosmetics data of one player, in the exact JSON shape the mod reads
// (see PlayerCosmeticData / ApiClient.parseProfile in the mod).
type Profile struct {
	UUID         string   `json:"uuid"`
	Username     string   `json:"username"`
	CustomNick   string   `json:"customNick"`
	ColorStart   string   `json:"colorStart"`
	ColorEnd     string   `json:"colorEnd"`
	IsBold       bool     `json:"isBold"`
	IsItalic     bool     `json:"isItalic"`
	VisualHeight float64  `json:"visualHeight"`
	Cosmetics    []string `json:"cosmetics"`
	UpdatedAt    int64    `json:"updatedAt"`
}

// SyncRequest is what the mod POSTs to /api/user/sync: the profile plus the Mojang serverId.
type SyncRequest struct {
	UUID         string   `json:"uuid"`
	Username     string   `json:"username"`
	CustomNick   string   `json:"customNick"`
	ColorStart   string   `json:"colorStart"`
	ColorEnd     string   `json:"colorEnd"`
	IsBold       bool     `json:"isBold"`
	IsItalic     bool     `json:"isItalic"`
	VisualHeight float64  `json:"visualHeight"`
	Cosmetics    []string `json:"cosmetics"`
	ServerID     string   `json:"serverId"`
}

const (
	maxNickLength   = 20
	minVisualHeight = 0.5
	maxVisualHeight = 2.0
	defaultColor    = "#FFFFFF"
)

var (
	hexColor     = regexp.MustCompile(`^#[0-9A-Fa-f]{6}$`)
	usernameRe   = regexp.MustCompile(`^[A-Za-z0-9_]{1,16}$`)
	serverIDRe   = regexp.MustCompile(`^-?[0-9a-fA-F]{1,64}$`)
	cosmeticIDRe = regexp.MustCompile(`^[a-z0-9_\-]{1,32}$`)
)

// normalizeUUID accepts a UUID with or without dashes and returns it lower-case with dashes,
// which is the form the mod's UUID.fromString expects.
func normalizeUUID(raw string) (string, error) {
	s := strings.ToLower(strings.ReplaceAll(strings.TrimSpace(raw), "-", ""))
	if len(s) != 32 {
		return "", errors.New("invalid uuid")
	}
	for _, c := range s {
		if !(c >= '0' && c <= '9' || c >= 'a' && c <= 'f') {
			return "", errors.New("invalid uuid")
		}
	}
	return s[0:8] + "-" + s[8:12] + "-" + s[12:16] + "-" + s[16:20] + "-" + s[20:32], nil
}

// sanitizeNick removes formatting codes and control characters and limits the length.
func sanitizeNick(nick string) string {
	var b strings.Builder
	for _, r := range strings.TrimSpace(nick) {
		if r == '§' || r == utf8.RuneError || unicode.IsControl(r) {
			continue
		}
		b.WriteRune(r)
	}
	out := b.String()
	if utf8.RuneCountInString(out) > maxNickLength {
		out = string([]rune(out)[:maxNickLength])
	}
	return strings.TrimSpace(out)
}

func sanitizeColor(color string) string {
	color = strings.TrimSpace(color)
	if !strings.HasPrefix(color, "#") {
		color = "#" + color
	}
	if !hexColor.MatchString(color) {
		return defaultColor
	}
	return strings.ToUpper(color)
}

func sanitizeHeight(h float64) float64 {
	if math.IsNaN(h) || math.IsInf(h, 0) || h == 0 {
		return 1.0
	}
	return math.Max(minVisualHeight, math.Min(maxVisualHeight, h))
}

func sanitizeCosmetics(ids []string) []string {
	out := make([]string, 0, len(ids))
	seen := map[string]bool{}
	for _, id := range ids {
		id = strings.ToLower(strings.TrimSpace(id))
		if !cosmeticIDRe.MatchString(id) || seen[id] {
			continue
		}
		seen[id] = true
		out = append(out, id)
		if len(out) >= 64 {
			break
		}
	}
	return out
}
