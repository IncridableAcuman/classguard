package client

import (
	"context"
	"net/http"
)

// BlockCount is the number of blocked lookups of one rule set on one day (map 8.14, D-262); never a site.
type BlockCount struct {
	Day       string `json:"day"`
	RuleSetID string `json:"ruleSetId"`
	Count     int64  `json:"count"`
}

// SendBlockCounts sends the counts of the last days (PUT /agent/v1/web-blocks); each is the total of its day, so a
// repeat changes nothing.
func (c *Client) SendBlockCounts(ctx context.Context, counts []BlockCount) error {
	body := struct {
		Counts []BlockCount `json:"counts"`
	}{counts}
	var out struct {
		Result string `json:"result"`
	}
	return c.send(ctx, http.MethodPut, "/agent/v1/web-blocks", body, &out)
}
