package httpapi

import (
	"bytes"
	"encoding/json"
	"log/slog"
	"net/http"
	"net/http/httptest"
	"reflect"
	"testing"
)

func TestParseAllowedOrigins(t *testing.T) {
	tests := []struct {
		name string
		raw  string
		want []string
	}{
		{name: "empty", raw: "", want: nil},
		{name: "wildcard", raw: "*", want: []string{"*"}},
		{
			name: "multiple with whitespace",
			raw:  " https://admin.pkwmmap.pl , , http://localhost:3000 ",
			want: []string{"https://admin.pkwmmap.pl", "http://localhost:3000"},
		},
	}

	for _, tc := range tests {
		t.Run(tc.name, func(t *testing.T) {
			got := ParseAllowedOrigins(tc.raw)
			if !reflect.DeepEqual(got, tc.want) {
				t.Fatalf("ParseAllowedOrigins(%q) = %#v, want %#v", tc.raw, got, tc.want)
			}
		})
	}
}

func TestCORSWildcardAndPreflight(t *testing.T) {
	handler := NewHandlerWithOptions(Options{
		Logger:         slog.New(slog.DiscardHandler),
		AllowedOrigins: []string{"*"},
	})

	req := httptest.NewRequest(http.MethodOptions, "/api/v1/beacons", nil)
	req.Header.Set("Origin", "http://localhost:3000")
	req.Header.Set("Access-Control-Request-Method", http.MethodGet)
	rec := httptest.NewRecorder()

	handler.ServeHTTP(rec, req)

	if rec.Code != http.StatusNoContent {
		t.Fatalf("expected status %d, got %d", http.StatusNoContent, rec.Code)
	}
	if got := rec.Header().Get("Access-Control-Allow-Origin"); got != "*" {
		t.Fatalf("expected Access-Control-Allow-Origin '*', got %q", got)
	}
	if got := rec.Header().Get("Access-Control-Allow-Methods"); got != corsAllowedMethods {
		t.Fatalf("expected Access-Control-Allow-Methods %q, got %q", corsAllowedMethods, got)
	}
	if got := rec.Header().Get("Access-Control-Allow-Headers"); got != corsAllowedHeaders {
		t.Fatalf("expected Access-Control-Allow-Headers %q, got %q", corsAllowedHeaders, got)
	}
	if got := rec.Header().Get("Access-Control-Expose-Headers"); got != corsExposedHeaders {
		t.Fatalf("expected Access-Control-Expose-Headers %q, got %q", corsExposedHeaders, got)
	}
}

func TestCORSExplicitOrigins(t *testing.T) {
	handler := NewHandlerWithOptions(Options{
		Logger:         slog.New(slog.DiscardHandler),
		AllowedOrigins: []string{"https://admin.pkwmmap.pl", "http://localhost:3000"},
	})

	t.Run("allowed origin gets echoed with Vary", func(t *testing.T) {
		req := httptest.NewRequest(http.MethodGet, "/health", nil)
		req.Header.Set("Origin", "http://localhost:3000")
		rec := httptest.NewRecorder()

		handler.ServeHTTP(rec, req)

		if rec.Code != http.StatusOK {
			t.Fatalf("expected status %d, got %d", http.StatusOK, rec.Code)
		}
		if got := rec.Header().Get("Access-Control-Allow-Origin"); got != "http://localhost:3000" {
			t.Fatalf("expected echoed origin, got %q", got)
		}
		if got := rec.Header().Get("Vary"); got != "Origin" {
			t.Fatalf("expected Vary=Origin, got %q", got)
		}
	})

	t.Run("disallowed origin gets no CORS header", func(t *testing.T) {
		req := httptest.NewRequest(http.MethodGet, "/health", nil)
		req.Header.Set("Origin", "https://evil.example")
		rec := httptest.NewRecorder()

		handler.ServeHTTP(rec, req)

		if got := rec.Header().Get("Access-Control-Allow-Origin"); got != "" {
			t.Fatalf("expected empty Access-Control-Allow-Origin, got %q", got)
		}
	})

	t.Run("404 response still includes CORS header for allowed origin", func(t *testing.T) {
		req := httptest.NewRequest(http.MethodGet, "/api/v1/missing", nil)
		req.Header.Set("Origin", "https://admin.pkwmmap.pl")
		rec := httptest.NewRecorder()

		handler.ServeHTTP(rec, req)

		if rec.Code != http.StatusNotFound {
			t.Fatalf("expected status %d, got %d", http.StatusNotFound, rec.Code)
		}
		if got := rec.Header().Get("Access-Control-Allow-Origin"); got != "https://admin.pkwmmap.pl" {
			t.Fatalf("expected allowed origin on 404, got %q", got)
		}
	})
}

func TestCORSDisabledWhenEmpty(t *testing.T) {
	handler := NewHandlerWithOptions(Options{
		Logger:         slog.New(slog.DiscardHandler),
		AllowedOrigins: nil,
	})

	req := httptest.NewRequest(http.MethodGet, "/health", nil)
	req.Header.Set("Origin", "http://localhost:3000")
	rec := httptest.NewRecorder()

	handler.ServeHTTP(rec, req)

	if got := rec.Header().Get("Access-Control-Allow-Origin"); got != "" {
		t.Fatalf("expected no CORS header when disabled, got %q", got)
	}
}

func TestRequestLoggerEmitsStructuredFields(t *testing.T) {
	var buf bytes.Buffer
	logger := slog.New(slog.NewJSONHandler(&buf, nil))

	handler := NewHandlerWithOptions(Options{
		Logger:         logger,
		AllowedOrigins: []string{"*"},
	})

	req := httptest.NewRequest(http.MethodGet, "/health", nil)
	rec := httptest.NewRecorder()

	handler.ServeHTTP(rec, req)

	var entry map[string]any
	if err := json.Unmarshal(buf.Bytes(), &entry); err != nil {
		t.Fatalf("failed to decode log entry %q: %v", buf.String(), err)
	}
	if entry["msg"] != "http request" {
		t.Fatalf("expected msg 'http request', got %v", entry["msg"])
	}
	if entry["method"] != http.MethodGet {
		t.Fatalf("expected method GET, got %v", entry["method"])
	}
	if entry["path"] != "/health" {
		t.Fatalf("expected path /health, got %v", entry["path"])
	}
	if entry["status"] != float64(http.StatusOK) {
		t.Fatalf("expected status 200, got %v", entry["status"])
	}
	if bytesLogged, ok := entry["bytes"].(float64); !ok || bytesLogged <= 0 {
		t.Fatalf("expected positive bytes logged, got %v", entry["bytes"])
	}
	if _, ok := entry["duration_ms"].(float64); !ok {
		t.Fatalf("expected numeric duration_ms, got %v", entry["duration_ms"])
	}
}

func TestRequestLoggerDefault200AndNilLogger(t *testing.T) {
	var buf bytes.Buffer
	logger := slog.New(slog.NewJSONHandler(&buf, nil))

	plain := RequestLogger(logger, http.HandlerFunc(func(w http.ResponseWriter, _ *http.Request) {
		_, _ = w.Write([]byte("ok"))
	}))

	rec := httptest.NewRecorder()
	plain.ServeHTTP(rec, httptest.NewRequest(http.MethodGet, "/plain", nil))

	var entry map[string]any
	if err := json.Unmarshal(buf.Bytes(), &entry); err != nil {
		t.Fatalf("failed to decode log entry: %v", err)
	}
	if entry["status"] != float64(http.StatusOK) {
		t.Fatalf("expected implicit status 200, got %v", entry["status"])
	}
	if entry["bytes"] != float64(2) {
		t.Fatalf("expected bytes 2, got %v", entry["bytes"])
	}

	nilHandler := RequestLogger(nil, http.HandlerFunc(func(w http.ResponseWriter, _ *http.Request) {
		w.WriteHeader(http.StatusNoContent)
	}))
	nilRec := httptest.NewRecorder()
	nilHandler.ServeHTTP(nilRec, httptest.NewRequest(http.MethodDelete, "/x", nil))
	if nilRec.Code != http.StatusNoContent {
		t.Fatalf("expected 204, got %d", nilRec.Code)
	}
}
