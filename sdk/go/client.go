// Package limitmesh checks request budgets over HTTP.
package limitmesh

import (
	"bytes"
	"context"
	"encoding/json"
	"fmt"
	"net/http"
	"strings"
	"time"
)

type Client struct {
	URL    string
	APIKey string
}

func (c Client) Check(ctx context.Context, key string, tokens int) (bool, error) {
	body, err := json.Marshal(map[string]any{"key": key, "tokens": tokens, "apiKey": c.APIKey})
	if err != nil {
		return false, err
	}
	url := strings.TrimRight(c.URL, "/") + "/api/ratelimit/check"
	req, err := http.NewRequestWithContext(ctx, http.MethodPost, url, bytes.NewReader(body))
	if err != nil {
		return false, err
	}
	req.Header.Set("Content-Type", "application/json")
	client := http.Client{Timeout: 2 * time.Second, CheckRedirect: func(*http.Request, []*http.Request) error {
		return http.ErrUseLastResponse
	}}
	resp, err := client.Do(req)
	if err != nil {
		return false, err
	}
	defer resp.Body.Close()
	if resp.StatusCode != 200 && resp.StatusCode != 429 {
		return false, fmt.Errorf("LimitMesh HTTP %d", resp.StatusCode)
	}
	var decision struct{ Allowed *bool }
	if err := json.NewDecoder(resp.Body).Decode(&decision); err != nil {
		return false, err
	}
	if decision.Allowed == nil || *decision.Allowed != (resp.StatusCode == 200) {
		return false, fmt.Errorf("invalid LimitMesh response")
	}
	return *decision.Allowed, nil
}
