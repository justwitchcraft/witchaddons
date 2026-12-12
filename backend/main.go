package main

import (
	"context"
	"errors"
	"log"
	"net/http"
	"os"
	"os/signal"
	"syscall"
	"time"
)

func env(key, fallback string) string {
	if v := os.Getenv(key); v != "" {
		return v
	}
	return fallback
}

func main() {
	addr := env("ADDR", ":8080")
	dataDir := env("DATA_DIR", "./data")
	adminToken := os.Getenv("ADMIN_TOKEN")
	trustProxy := os.Getenv("TRUST_PROXY") == "true"
	mojangURL := env("MOJANG_SESSION_URL", "https://sessionserver.mojang.com")

	store, err := NewStore(dataDir)
	if err != nil {
		log.Fatalf("could not open store: %v", err)
	}
	srv := &http.Server{
		Addr:              addr,
		Handler:           NewServer(store, NewMojangVerifier(mojangURL), adminToken, trustProxy).Routes(),
		ReadHeaderTimeout: 5 * time.Second,
		ReadTimeout:       15 * time.Second,
		WriteTimeout:      30 * time.Second,
		IdleTimeout:       60 * time.Second,
	}

	go func() {
		log.Printf("WitchAddons cosmetics backend listening on %s (data: %s)", addr, dataDir)
		if adminToken == "" {
			log.Printf("ADMIN_TOKEN is not set: admin endpoints are disabled")
		}
		if err := srv.ListenAndServe(); err != nil && !errors.Is(err, http.ErrServerClosed) {
			log.Fatalf("server error: %v", err)
		}
	}()

	stop := make(chan os.Signal, 1)
	signal.Notify(stop, os.Interrupt, syscall.SIGTERM)
	<-stop
	ctx, cancel := context.WithTimeout(context.Background(), 10*time.Second)
	defer cancel()
	_ = srv.Shutdown(ctx)
	log.Printf("stopped")
}
