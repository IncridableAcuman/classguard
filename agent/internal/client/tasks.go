package client

import (
	"context"
	"net/http"
	"net/url"
)

// Task is one typed device task (map section 11, D-200, D-201; FR-AGENT-006).
type Task struct {
	ID               string `json:"id"`
	Kind             string `json:"kind"`
	Command          string `json:"command"`
	ExpiresInSeconds int64  `json:"expiresInSeconds"`
}

// TaskResult is the one final result of a task.
type TaskResult struct {
	Result  string `json:"result"` // succeeded or failed
	Message string `json:"message,omitempty"`
	Output  string `json:"output,omitempty"`
}

// Tasks fetches the open tasks of this device (GET /agent/v1/tasks).
func (c *Client) Tasks(ctx context.Context) ([]Task, error) {
	var out struct {
		Tasks []Task `json:"tasks"`
	}
	req, err := http.NewRequestWithContext(ctx, http.MethodGet, c.base+"/agent/v1/tasks", nil)
	if err != nil {
		return nil, err
	}
	req.Header.Set("Accept", "application/json")
	if _, err := c.do(req, &out); err != nil {
		return nil, err
	}
	return out.Tasks, nil
}

// SendTaskResult reports the result of one task (POST /agent/v1/tasks/{id}/result).
func (c *Client) SendTaskResult(ctx context.Context, id string, r TaskResult) error {
	var out struct {
		Result string `json:"result"`
	}
	return c.post(ctx, "/agent/v1/tasks/"+url.PathEscape(id)+"/result", r, &out)
}
