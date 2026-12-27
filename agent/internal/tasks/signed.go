package tasks

import (
	"bytes"
	"crypto/ed25519"
	"encoding/base64"
	"encoding/json"
	"errors"
	"strings"
	"time"

	"uz.classguard/agent/internal/client"
)

// Signed tasks (map 11, D-256): the server signs every task with the rules key (Ed25519, key change of D-249
// included). The agent runs only the signed kind and command, and only when the document names this device and the
// task id it was delivered with; an unsigned, changed or foreign task is refused and reported as failed.

const (
	signedPurpose = "device-task"
	signedFormat  = 1
)

// signedTask is the document the server signs.
type signedTask struct {
	Purpose   string    `json:"purpose"`
	Format    int       `json:"format"`
	TaskID    string    `json:"taskId"`
	DeviceID  string    `json:"deviceId"`
	Kind      string    `json:"kind"`
	Command   *string   `json:"command"`
	IssuedAt  time.Time `json:"issuedAt"`
	ExpiresAt time.Time `json:"expiresAt"`
	// Package and ProgramName are the subject of install and uninstall tasks (D-258).
	Package     *Package `json:"package"`
	ProgramName string   `json:"programName"`
	// ScreenSessionID and Viewer are the subject of a screen task (D-270).
	ScreenSessionID string `json:"screenSessionId"`
	Viewer          string `json:"viewer"`
	// Control asks for mouse and keyboard too (D-272); the helper never plays inputs without it.
	Control bool `json:"control"`
	// Wake names the computer a wake task wakes: its hardware addresses and last IPv4 addresses (D-280).
	Wake *WakeTarget `json:"wake"`
	// LockMinutes and LockMessage are the length and the notice of a screen_lock task (D-280).
	LockMinutes int    `json:"lockMinutes"`
	LockMessage string `json:"lockMessage"`
}

// WakeTarget is the computer a wake task wakes (D-280).
type WakeTarget struct {
	DeviceID  string   `json:"deviceId"`
	MACs      []string `json:"macs"`
	Addresses []string `json:"addresses"`
}

// errRefused is a reason to refuse a task; its text goes to the console as the task's message.
type errRefused string

func (e errRefused) Error() string { return "refused: " + string(e) }

// verify answers the task as signed by the server, or why it is refused. A signed task whose expiry lies more than
// the journal's keep time in the past is refused: within that time the journal already stops a repeat, so a task
// can never be replayed, and a computer clock off by up to a day does not refuse valid tasks.
func (l *Loop) verify(t client.Task) (client.Task, error) {
	out, _, err := l.verified(t)
	return out, err
}

// verified is verify with the whole signed document, for the package or program of software tasks (D-258).
func (l *Loop) verified(t client.Task) (client.Task, *signedTask, error) {
	if t.Signed == nil {
		return t, nil, errRefused("not signed by the server")
	}
	if l.Keys == nil {
		return t, nil, errRefused("no rules key to check the signature")
	}
	keys, err := l.Keys()
	if err != nil {
		return t, nil, errRefused("no rules key to check the signature")
	}
	key, ok := keys.ForID(t.Signed.KeyID)
	if !ok {
		return t, nil, errRefused("no rules key to check the signature")
	}
	data, err := base64.StdEncoding.DecodeString(t.Signed.Document)
	if err != nil {
		return t, nil, errRefused("signature does not verify")
	}
	signature, err := base64.StdEncoding.DecodeString(t.Signed.Signature)
	if err != nil || !ed25519.Verify(key, data, signature) {
		return t, nil, errRefused("signature does not verify")
	}
	var d signedTask
	if err := json.NewDecoder(bytes.NewReader(data)).Decode(&d); err != nil {
		return t, nil, errRefused("signed task is not readable")
	}
	switch {
	case d.Purpose != signedPurpose || d.Format != signedFormat:
		return t, nil, errRefused("not a signed task of a known format")
	case l.Device == "" || !strings.EqualFold(d.DeviceID, l.Device):
		return t, nil, errRefused("signed for another computer")
	case !strings.EqualFold(d.TaskID, t.ID):
		return t, nil, errRefused("signed for another task")
	case d.ExpiresAt.IsZero() || l.Now().After(d.ExpiresAt.Add(keep)):
		return t, nil, errRefused("expired")
	}
	out := client.Task{ID: t.ID, Kind: d.Kind, ExpiresInSeconds: t.ExpiresInSeconds, Signed: t.Signed}
	if d.Command != nil {
		out.Command = *d.Command
	}
	return out, &d, nil
}

// asRefusal is the message of a refusal, or empty for another error.
func asRefusal(err error) string {
	var r errRefused
	if errors.As(err, &r) {
		return r.Error()
	}
	return ""
}
