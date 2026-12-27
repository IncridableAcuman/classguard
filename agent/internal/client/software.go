package client

import (
	"context"
	"fmt"
	"io"
	"net/http"
	"net/url"
)

// SoftwarePackage writes the file of a software package (map 9.7, D-258) to w; the server gives it only while this
// device has an open install task for it. More than limit bytes is an error.
func (c *Client) SoftwarePackage(ctx context.Context, id string, w io.Writer, limit int64) error {
	ctx, cancel := context.WithTimeout(ctx, downloadTime)
	defer cancel()
	req, err := http.NewRequestWithContext(ctx, http.MethodGet,
		c.base+"/agent/v1/software/"+url.PathEscape(id)+"/file", nil)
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
		return fmt.Errorf("the file is larger than %d bytes", limit-1)
	}
	return nil
}
