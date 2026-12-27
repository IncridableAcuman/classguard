package update

import (
	"context"
	"errors"
	"os"
	"time"
)

const lockFile = "worker.lock"

// ErrOtherWorker: another worker holds the lock of the data directory.
var ErrOtherWorker = errors.New("another agent worker runs with this data directory")

// Lock makes sure only one worker uses the data directory: two workers would send the same heartbeat counter and
// look like a copied device (FR-DEV-003). It waits up to wait for an ending worker, for example one the launcher is
// still stopping. The lock ends with the process.
func Lock(ctx context.Context, dir string, wait time.Duration) (*os.File, error) {
	deadline := time.Now().Add(wait)
	for {
		f, ok, err := lock(dir)
		if err != nil {
			return nil, err
		}
		if ok {
			return f, nil
		}
		if time.Now().After(deadline) {
			return nil, ErrOtherWorker
		}
		select {
		case <-ctx.Done():
			return nil, ctx.Err()
		case <-time.After(500 * time.Millisecond):
		}
	}
}
