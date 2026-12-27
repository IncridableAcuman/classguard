//go:build linux

package bell

import (
	"context"
	"errors"
	"os"
	"os/exec"
	"time"
)

// Play writes the sound to a temporary file and plays it with paplay or aplay, whichever is installed.
func Play(ctx context.Context, sound string, times int) error {
	var player string
	for _, p := range []string{"paplay", "aplay"} {
		if path, err := exec.LookPath(p); err == nil {
			player = path
			break
		}
	}
	if player == "" {
		return errors.New("no sound player (paplay or aplay) installed")
	}
	f, err := os.CreateTemp("", "classguard-bell-*.wav")
	if err != nil {
		return err
	}
	defer os.Remove(f.Name())
	if _, err := f.Write(Wave(sound, times)); err != nil {
		f.Close()
		return err
	}
	f.Close()
	ctx, cancel := context.WithTimeout(ctx, 30*time.Second)
	defer cancel()
	args := []string{f.Name()}
	if len(player) >= 5 && player[len(player)-5:] == "aplay" {
		args = []string{"-q", f.Name()}
	}
	return exec.CommandContext(ctx, player, args...).Run()
}

// RunHelper exists only on Windows.
func RunHelper([]string) error { return errors.New("bell-helper is used only on Windows") }
