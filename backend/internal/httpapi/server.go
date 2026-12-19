package httpapi

import (
	"encoding/json"
	"log/slog"
	"net/http"
)

// Options configures optional middleware dependencies for the HTTP handler.
type Options struct {
	Logger         *slog.Logger
	AllowedOrigins []string
}

type errorEnvelope struct {
	Error errorBody `json:"error"`
}

type errorBody struct {
	Code    string `json:"code"`
	Message string `json:"message"`
}

// NewHandler returns the root HTTP handler with default options.
func NewHandler() http.Handler {
	return NewHandlerWithOptions(Options{
		AllowedOrigins: []string{"*"},
	})
}

// NewHandlerWithOptions returns the root HTTP handler configured with CORS and request logging.
func NewHandlerWithOptions(opts Options) http.Handler {
	mux := http.NewServeMux()
	mux.HandleFunc("GET /health", handleHealth)

	router := http.HandlerFunc(func(w http.ResponseWriter, r *http.Request) {
		h, pattern := mux.Handler(r)
		if pattern != "" {
			h.ServeHTTP(w, r)
			return
		}

		// Let ServeMux classify unmatched requests (404 vs 405 + Allow header) and format as JSON.
		rec := &unmatchedRecorder{header: make(http.Header)}
		h.ServeHTTP(rec, r)
		if allow := rec.header.Get("Allow"); allow != "" {
			w.Header().Set("Allow", allow)
		}
		if rec.status == http.StatusMethodNotAllowed {
			WriteError(w, http.StatusMethodNotAllowed, "METHOD_NOT_ALLOWED", "method not allowed")
			return
		}
		WriteError(w, http.StatusNotFound, "NOT_FOUND", "route not found")
	})

	return RequestLogger(opts.Logger, CORSMiddleware(opts.AllowedOrigins, router))
}

type unmatchedRecorder struct {
	header http.Header
	status int
}

func (u *unmatchedRecorder) Header() http.Header         { return u.header }
func (u *unmatchedRecorder) WriteHeader(code int)        { u.status = code }
func (u *unmatchedRecorder) Write(b []byte) (int, error) { return len(b), nil }

func handleHealth(w http.ResponseWriter, _ *http.Request) {
	WriteJSON(w, http.StatusOK, map[string]string{"status": "ok"})
}

// WriteJSON encodes payload as JSON and writes it with the given HTTP status code.
func WriteJSON(w http.ResponseWriter, status int, payload any) {
	data, err := json.Marshal(payload)
	if err != nil {
		w.Header().Set("Content-Type", "application/json")
		w.WriteHeader(http.StatusInternalServerError)
		_, _ = w.Write([]byte(`{"error":{"code":"INTERNAL_ERROR","message":"failed to encode response"}}`))
		return
	}

	w.Header().Set("Content-Type", "application/json")
	w.WriteHeader(status)
	_, _ = w.Write(data)
}

// WriteError writes an API error response matching docs/api-contract.md.
func WriteError(w http.ResponseWriter, status int, code, message string) {
	WriteJSON(w, status, errorEnvelope{
		Error: errorBody{
			Code:    code,
			Message: message,
		},
	})
}
