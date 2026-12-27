package client

import (
	"bytes"
	"context"
	"encoding/json"
	"errors"
	"io"
	"net/http"
	"net/url"
)

// Screen sessions with consent (map 11.7 and 11.8, D-270).

// ErrScreenEnded is the answer 410: the session is over and the agent stops.
var ErrScreenEnded = errors.New("the screen session has ended")

// ScreenStart asks whether the session still waits for the answer of the person at the computer.
func (c *Client) ScreenStart(ctx context.Context, id string) (viewer string, limitSeconds int64, err error) {
	var out struct {
		Viewer       string `json:"viewer"`
		LimitSeconds int64  `json:"limitSeconds"`
	}
	err = c.screen(ctx, http.MethodPost, id, "start", "application/json", []byte("{}"), &out)
	return out.Viewer, out.LimitSeconds, err
}

// ScreenAnswer reports the answer: accepted, or refused with reason refused, no_answer, not_supported or failed.
func (c *Client) ScreenAnswer(ctx context.Context, id string, accepted bool, reason string) error {
	body := map[string]any{"accepted": accepted}
	if !accepted {
		body["reason"] = reason
	}
	data, _ := json.Marshal(body)
	return c.screen(ctx, http.MethodPost, id, "answer", "application/json", data, nil)
}

// ScreenFrame sends one picture (JPEG); ErrScreenEnded tells the agent to stop.
func (c *Client) ScreenFrame(ctx context.Context, id string, jpeg []byte) error {
	return c.screen(ctx, http.MethodPut, id, "frame", "image/jpeg", jpeg, nil)
}

// ScreenEnd reports that the person at the computer stopped the session (user) or the agent could not go on (failed).
func (c *Client) ScreenEnd(ctx context.Context, id string, reason string) error {
	data, _ := json.Marshal(map[string]string{"reason": reason})
	return c.screen(ctx, http.MethodPost, id, "end", "application/json", data, nil)
}

// ScreenInput fetches the viewer's waiting inputs of a session with control (D-272); the server waits up to ten
// seconds for the first one. ErrScreenEnded tells the agent to stop.
func (c *Client) ScreenInput(ctx context.Context, id string) ([]json.RawMessage, error) {
	var out struct {
		Events []json.RawMessage `json:"events"`
	}
	err := c.screen(ctx, http.MethodGet, id, "input", "application/json", nil, &out)
	return out.Events, err
}

func (c *Client) screen(ctx context.Context, method, id, action, contentType string, body []byte, out any) error {
	req, err := http.NewRequestWithContext(ctx, method,
		c.base+"/agent/v1/screen-sessions/"+url.PathEscape(id)+"/"+action, bytes.NewReader(body))
	if err != nil {
		return err
	}
	req.Header.Set("Content-Type", contentType)
	req.Header.Set("Accept", "application/json")
	resp, err := c.http.Do(req)
	if err != nil {
		return err
	}
	defer resp.Body.Close()
	answer, err := io.ReadAll(io.LimitReader(resp.Body, 1<<16))
	if err != nil {
		return err
	}
	if resp.StatusCode == http.StatusGone {
		return ErrScreenEnded
	}
	if resp.StatusCode/100 != 2 {
		e := &Error{Status: resp.StatusCode}
		var problem struct {
			Code  string `json:"code"`
			Field string `json:"field"`
		}
		if json.Unmarshal(answer, &problem) == nil {
			e.Code, e.Field = problem.Code, problem.Field
		}
		return e
	}
	if out == nil || len(answer) == 0 {
		return nil
	}
	return json.Unmarshal(answer, out)
}
