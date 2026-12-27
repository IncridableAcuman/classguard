// Command classguard-release makes and signs agent releases on the offline signing computer (ADR-019,
// SECURITY_ARCHITECTURE §5, map 6.10). The server never holds a private key: it only checks signatures with the two
// public keys, as the agent does.
//
//	classguard-release keygen -out FILE                 writes a private key (keep it offline) and prints the public key
//	classguard-release public -key FILE                 prints the public key of a private key
//	classguard-release sign -key FILE -key-id primary|reserve -version 1.2.3 -os windows -arch amd64 -file PROGRAM [-downgrade] -out release.json
//	classguard-release verify -release release.json -file PROGRAM -primary BASE64 [-reserve BASE64]
//
// The release file (keyId, description, signature) and the program are uploaded together on the console's Agent
// releases page. The public keys go into the agent program when it is built:
//
//	go build -ldflags "-X uz.classguard/agent/internal/update.PrimaryKey=... -X uz.classguard/agent/internal/update.ReserveKey=..."
package main

import (
	"crypto/ed25519"
	"crypto/rand"
	"crypto/sha256"
	"encoding/base64"
	"encoding/hex"
	"encoding/json"
	"errors"
	"flag"
	"fmt"
	"io"
	"os"
	"strings"

	"uz.classguard/agent/internal/update"
)

func main() {
	if len(os.Args) < 2 {
		usage()
	}
	var err error
	switch os.Args[1] {
	case "keygen":
		err = keygen(os.Args[2:])
	case "public":
		err = public(os.Args[2:])
	case "sign":
		err = sign(os.Args[2:])
	case "verify":
		err = verify(os.Args[2:])
	default:
		usage()
	}
	if err != nil {
		fmt.Fprintln(os.Stderr, "classguard-release:", err)
		os.Exit(1)
	}
}

func usage() {
	fmt.Fprintln(os.Stderr, "usage: classguard-release keygen|public|sign|verify [options]")
	os.Exit(2)
}

func keygen(args []string) error {
	fs := flag.NewFlagSet("keygen", flag.ExitOnError)
	out := fs.String("out", "", "file for the private key (created, never overwritten)")
	_ = fs.Parse(args)
	if *out == "" {
		return errors.New("keygen needs -out")
	}
	pub, priv, err := ed25519.GenerateKey(rand.Reader)
	if err != nil {
		return err
	}
	f, err := os.OpenFile(*out, os.O_CREATE|os.O_EXCL|os.O_WRONLY, 0o600)
	if err != nil {
		return err
	}
	if _, err := fmt.Fprintln(f, base64.StdEncoding.EncodeToString(priv.Seed())); err != nil {
		f.Close()
		return err
	}
	if err := f.Close(); err != nil {
		return err
	}
	fmt.Println(base64.StdEncoding.EncodeToString(pub))
	return nil
}

func loadKey(path string) (ed25519.PrivateKey, error) {
	data, err := os.ReadFile(path)
	if err != nil {
		return nil, err
	}
	seed, err := base64.StdEncoding.DecodeString(strings.TrimSpace(string(data)))
	if err != nil || len(seed) != ed25519.SeedSize {
		return nil, errors.New("the key file does not hold a private key of keygen")
	}
	return ed25519.NewKeyFromSeed(seed), nil
}

func public(args []string) error {
	fs := flag.NewFlagSet("public", flag.ExitOnError)
	keyFile := fs.String("key", "", "private key file")
	_ = fs.Parse(args)
	key, err := loadKey(*keyFile)
	if err != nil {
		return err
	}
	fmt.Println(base64.StdEncoding.EncodeToString(key.Public().(ed25519.PublicKey)))
	return nil
}

func digest(path string) (int64, string, error) {
	f, err := os.Open(path)
	if err != nil {
		return 0, "", err
	}
	defer f.Close()
	h := sha256.New()
	n, err := io.Copy(h, f)
	return n, hex.EncodeToString(h.Sum(nil)), err
}

func sign(args []string) error {
	fs := flag.NewFlagSet("sign", flag.ExitOnError)
	keyFile := fs.String("key", "", "private key file")
	keyID := fs.String("key-id", update.KeyPrimary, "primary or reserve")
	version := fs.String("version", "", "version MAJOR.MINOR.PATCH, the same as the program's -X main.Version")
	system := fs.String("os", "windows", "system: windows or linux")
	arch := fs.String("arch", "amd64", "processor: amd64 or arm64")
	file := fs.String("file", "", "the program file")
	downgrade := fs.Bool("downgrade", false, "allow computers with a newer version to return to this one")
	out := fs.String("out", "release.json", "release file to write")
	_ = fs.Parse(args)
	if *keyID != update.KeyPrimary && *keyID != update.KeyReserve {
		return errors.New("-key-id is primary or reserve")
	}
	key, err := loadKey(*keyFile)
	if err != nil {
		return err
	}
	size, sum, err := digest(*file)
	if err != nil {
		return err
	}
	d := update.Description{Format: update.Format, Version: *version, OS: *system, Arch: *arch, Size: size,
		SHA256: sum, DowngradeAllowed: *downgrade}
	data, err := json.Marshal(d)
	if err != nil {
		return err
	}
	if _, err := update.Parse(data); err != nil {
		return err
	}
	signed := update.Signed{KeyID: *keyID, Description: base64.StdEncoding.EncodeToString(data),
		Signature: base64.StdEncoding.EncodeToString(ed25519.Sign(key, data))}
	text, err := json.MarshalIndent(signed, "", "  ")
	if err != nil {
		return err
	}
	if err := os.WriteFile(*out, append(text, '\n'), 0o644); err != nil {
		return err
	}
	fmt.Printf("signed %s %s/%s, %d bytes, sha256 %s\n", d.Version, d.OS, d.Arch, d.Size, d.SHA256)
	return nil
}

func verify(args []string) error {
	fs := flag.NewFlagSet("verify", flag.ExitOnError)
	release := fs.String("release", "release.json", "release file")
	file := fs.String("file", "", "the program file")
	primary := fs.String("primary", "", "primary public key (base64)")
	reserve := fs.String("reserve", "", "reserve public key (base64)")
	_ = fs.Parse(args)
	data, err := os.ReadFile(*release)
	if err != nil {
		return err
	}
	var s update.Signed
	if err := json.Unmarshal(data, &s); err != nil {
		return err
	}
	keys := update.Keys{}
	for id, v := range map[string]string{update.KeyPrimary: *primary, update.KeyReserve: *reserve} {
		if raw, err := base64.StdEncoding.DecodeString(v); err == nil && len(raw) == ed25519.PublicKeySize {
			keys[id] = ed25519.PublicKey(raw)
		}
	}
	raw, _ := base64.StdEncoding.DecodeString(s.Description)
	d, err := update.Parse(raw)
	if err != nil {
		return err
	}
	if _, err := update.Verify(s, keys, d.OS, d.Arch, ""); err != nil {
		return err
	}
	size, sum, err := digest(*file)
	if err != nil {
		return err
	}
	if size != d.Size || sum != d.SHA256 {
		return errors.New("the program file does not match the description")
	}
	fmt.Printf("valid: %s %s/%s signed with the %s key\n", d.Version, d.OS, d.Arch, s.KeyID)
	return nil
}
