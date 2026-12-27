package client

import (
	"context"
	"fmt"
	"io"
	"net/http"
	"net/url"
)

// SiteCategoryList writes the list of a site category (map 8.6, D-263) to w; more than limit bytes is an error. The
// caller checks the SHA-256 the signed rules name.
func (c *Client) SiteCategoryList(ctx context.Context, id string, w io.Writer, limit int64) error {
	ctx, cancel := context.WithTimeout(ctx, downloadTime)
	defer cancel()
	req, err := http.NewRequestWithContext(ctx, http.MethodGet,
		c.base+"/agent/v1/site-categories/"+url.PathEscape(id), nil)
	if err != nil {
		return err
	}
	req.Header.Set("Accept", "application/octet-stream")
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
		return fmt.Errorf("the list is larger than %d bytes", limit-1)
	}
	return nil
}
