package screen

import (
	"errors"
	"unicode"
)

// Remote control with consent (map 11.9, D-272). The viewer's inputs come from the server only in a session whose
// signed task asked for control and which the person at the computer accepted with control named in the question.
// The helper checks every input again against this list before it plays it: clicks, scrolls and typed text at the
// person's own rights, and a fixed list of keys, so no Windows key, no Ctrl+Alt+Del and no other system keys.

// Event is one input of the viewer. X and Y are a share (0 to 1) of the whole desktop picture.
type Event struct {
	Type   string  `json:"type"`
	X      float64 `json:"x,omitempty"`
	Y      float64 `json:"y,omitempty"`
	Button string  `json:"button,omitempty"`
	Count  int     `json:"count,omitempty"`
	Dy     int     `json:"dy,omitempty"`
	Text   string  `json:"text,omitempty"`
	Key    string  `json:"key,omitempty"`
}

// Keys are the keys and combinations the viewer may press; the same list as the server's.
var Keys = map[string]bool{
	"enter": true, "tab": true, "backspace": true, "escape": true, "delete": true, "space": true, "up": true,
	"down": true, "left": true, "right": true, "home": true, "end": true, "pageup": true, "pagedown": true, "f5": true,
	"ctrl+a": true, "ctrl+c": true, "ctrl+v": true, "ctrl+x": true, "ctrl+z": true, "ctrl+y": true, "ctrl+s": true,
	"ctrl+f": true, "alt+tab": true, "alt+f4": true, "shift+tab": true,
}

// MaxText bounds one piece of typed text.
const MaxText = 200

// ErrInput is the answer for an input outside the list.
var ErrInput = errors.New("input not allowed")

// Check answers whether the helper may play the input.
func Check(e Event) error {
	inside := func() bool { return e.X >= 0 && e.X <= 1 && e.Y >= 0 && e.Y <= 1 }
	switch e.Type {
	case "click":
		if !inside() || (e.Button != "left" && e.Button != "right") || (e.Count != 1 && e.Count != 2) {
			return ErrInput
		}
	case "scroll":
		if !inside() || e.Dy == 0 || e.Dy > 10 || e.Dy < -10 {
			return ErrInput
		}
	case "text":
		if e.Text == "" || len([]rune(e.Text)) > MaxText {
			return ErrInput
		}
		for _, r := range e.Text {
			if unicode.IsControl(r) {
				return ErrInput
			}
		}
	case "key":
		if !Keys[e.Key] {
			return ErrInput
		}
	default:
		return ErrInput
	}
	return nil
}
