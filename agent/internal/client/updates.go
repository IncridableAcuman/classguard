package client

import (
	"context"
	"fmt"
	"io"
	"net/http"
	"net/url"
	"time"
)

// UpdateOffer is the release the heartbeat answer offers (FR-AGENT-008, FR-AGENT-009); the agent fetches the signed
// description and checks it itself.
type UpdateOffer struct {
	ReleaseID string `json:"releaseId"`
	Version   string `json:"version"`
}

// SignedRelease is the answer of GET /agent/v1/updates/{id}.
type SignedRelease struct {
	KeyID       string `json:"keyId"`
	Description string `json:"description"`
	Signature   string `json:"signature"`
}

// UpdateResult is the body of POST /agent/v1/updates/{id}/result.
type UpdateResult struct {
	Result  string `json:"result"`
	Reason  string `json:"reason,omitempty"`
	Version string `json:"version,omitempty"`
}

// downloadTime bounds the download of a program file.
const downloadTime = 15 * time.Minute

// Release fetches the signed description of a release.
func (c *Client) Release(ctx context.Context, id string) (SignedRelease, error) {
	var out SignedRelease
	req, err := http.NewRequestWithContext(ctx, http.MethodGet, c.base+"/agent/v1/updates/"+url.PathEscape(id), nil)
	if err != nil {
		return out, err
	}
	req.Header.Set("Accept", "application/json")
	_, err = c.do(req, &out)
	return out, err
}

// ReleasePackage writes the program file of a release to w; more than limit bytes is an error.
func (c *Client) ReleasePackage(ctx context.Context, id string, w io.Writer, limit int64) error {
	ctx, cancel := context.WithTimeout(ctx, downloadTime)
	defer cancel()
	req, err := http.NewRequestWithContext(ctx, http.MethodGet,
		c.base+"/agent/v1/updates/"+url.PathEscape(id)+"/package", nil)
	if err != nil {
		return err
	}
	req.Header.Set("Accept", "application/octet-stream")
	// The client's own 30 s limit is for small answers; the download has its own.
	download := &http.Client{Transport: c.transport}
	resp, err := download.Do(req)
	if err != nil {
		return err
	}
	defer resp.Body.Close()
	if resp.StatusCode != http.StatusOK {
		return &Error{Status: resp.StatusCode}
	}
	n, err := io.Copy(w, io.LimitReader(resp.Body, limit))
	if err != nil {
		return err
	}
	if n >= limit {
		return fmt.Errorf("the file is larger than %d bytes", limit-1)
	}
	return nil
}

// SendUpdateResult reports what happened to a release.
func (c *Client) SendUpdateResult(ctx context.Context, id string, r UpdateResult) error {
	return c.post(ctx, "/agent/v1/updates/"+url.PathEscape(id)+"/result", r, &struct{}{})
}
