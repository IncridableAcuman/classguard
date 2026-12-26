//go:build !windows

package devicekey

// Default on other systems keeps the key in a file readable only by its owner (0600 in a 0700 directory); the
// Linux agent decides its own protection later (M4-2 sheet Q4).
func Default() Protector { return plainFile{} }

type plainFile struct{}

func (plainFile) Kind() string                        { return "file" }
func (plainFile) Seal(plain []byte) ([]byte, error)   { return append([]byte(nil), plain...), nil }
func (plainFile) Open(sealed []byte) ([]byte, error)  { return append([]byte(nil), sealed...), nil }
