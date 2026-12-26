package main

import (
	"encoding/json"
	"os"

	"uz.classguard/backup/internal/state"
)

func printState(s state.State) error {
	enc := json.NewEncoder(os.Stdout)
	enc.SetIndent("", "  ")
	return enc.Encode(s)
}
