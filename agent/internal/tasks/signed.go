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

// Signed tasks (map 11, D-254): the server signs every task with the rules key (Ed25519, key change of D-249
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
}

// errRefused is a reason to refuse a task; its text goes to the console as the task's message.
type errRefused string

func (e errRefused) Error() string { return "refused: " + string(e) }

// verify answers the task as signed by the server, or why it is refused. A signed task whose expiry lies more than
// the journal's keep time in the past is refused: within that time the journal already stops a repeat, so a task
// can never be replayed, and a computer clock off by up to a day does not refuse valid tasks.
func (l *Loop) verify(t client.Task) (client.Task, error) {
	if t.Signed == nil {
		return t, errRefused("not signed by the server")
	}
	if l.Keys == nil {
		return t, errRefused("no rules key to check the signature")
	}
	keys, err := l.Keys()
	if err != nil {
		return t, errRefused("no rules key to check the signature")
	}
	key, ok := keys.ForID(t.Signed.KeyID)
	if !ok {
		return t, errRefused("no rules key to check the signature")
	}
	data, err := base64.StdEncoding.DecodeString(t.Signed.Document)
	if err != nil {
		return t, errRefused("signature does not verify")
	}
	signature, err := base64.StdEncoding.DecodeString(t.Signed.Signature)
	if err != nil || !ed25519.Verify(key, data, signature) {
		return t, errRefused("signature does not verify")
	}
	var d signedTask
	if err := json.NewDecoder(bytes.NewReader(data)).Decode(&d); err != nil {
		return t, errRefused("signed task is not readable")
	}
	switch {
	case d.Purpose != signedPurpose || d.Format != signedFormat:
		return t, errRefused("not a signed task of a known format")
	case l.Device == "" || !strings.EqualFold(d.DeviceID, l.Device):
		return t, errRefused("signed for another computer")
	case !strings.EqualFold(d.TaskID, t.ID):
		return t, errRefused("signed for another task")
	case d.ExpiresAt.IsZero() || l.Now().After(d.ExpiresAt.Add(keep)):
		return t, errRefused("expired")
	}
	out := client.Task{ID: t.ID, Kind: d.Kind, ExpiresInSeconds: t.ExpiresInSeconds, Signed: t.Signed}
	if d.Command != nil {
		out.Command = *d.Command
	}
	return out, nil
}

// asRefusal is the message of a refusal, or empty for another error.
func asRefusal(err error) string {
	var r errRefused
	if errors.As(err, &r) {
		return r.Error()
	}
	return ""
}
