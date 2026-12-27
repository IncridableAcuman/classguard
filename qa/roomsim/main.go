// Command classguard-roomsim simulates the devices of one room for the room-device API of the AI Smart Classroom
// (D-277) while there is no real camera, counter or sensor: it sends readings like a gateway would, with the key of a
// room device made on the console's Room devices page. Pupils come in, the air warms up and CO2 rises during a
// lesson, everybody leaves at the break. It sends numbers only, exactly like a real device (D-276).
//
//	go run ./roomsim -url https://localhost:8473 -ca "$CLASSGUARD_QA_CA" -key-file room.key -kind gateway \
//	    -pupils 24 -interval 10s -duration 5m
//
// -kind says which values to send: people_counter (people, entries, exits), environment (temperature, humidity, CO2,
// light), camera (people, entries, exits) or gateway (all). -event fall or unusual sends one safety event at the start
// (camera or gateway only). Run it only against a test server.
package main

import (
	"bytes"
	"crypto/tls"
	"crypto/x509"
	"encoding/json"
	"flag"
	"fmt"
	"io"
	"math"
	"math/rand/v2"
	"net/http"
	"os"
	"strings"
	"time"
)

type reading struct {
	People      *int     `json:"people,omitempty"`
	Entries     *int     `json:"entries,omitempty"`
	Exits       *int     `json:"exits,omitempty"`
	Temperature *float64 `json:"temperature,omitempty"`
	Humidity    *float64 `json:"humidity,omitempty"`
	CO2         *int     `json:"co2,omitempty"`
	Light       *int     `json:"light,omitempty"`
	Event       string   `json:"event,omitempty"`
}

// room is the simulated room: a lesson of lessonSteps readings, then a break of breakSteps.
type room struct {
	pupils, people, step int
	co2, temperature     float64
}

const lessonSteps, breakSteps = 18, 6

func (r *room) next() (people, entries, exits int, temperature, humidity float64, co2, light int) {
	inLesson := r.step%(lessonSteps+breakSteps) < lessonSteps
	r.step++
	target := 0
	if inLesson {
		target = r.pupils
	}
	switch {
	case r.people < target:
		entries = min(target-r.people, 3+rand.IntN(6))
	case r.people > target:
		exits = min(r.people-target, 4+rand.IntN(8))
	}
	r.people += entries - exits
	// CO2 rises about 40 ppm per reading with a full room and falls back towards 450 when it empties.
	r.co2 += float64(r.people)*1.6 - (r.co2-450)*0.08
	r.temperature += float64(r.people)*0.004 - (r.temperature-21)*0.05
	humidity = 40 + float64(r.people)*0.3 + rand.Float64()*2
	light = 280 + rand.IntN(60)
	return r.people, entries, exits, math.Round(r.temperature*10) / 10, math.Round(humidity*10) / 10,
		int(r.co2), light
}

func main() {
	url := flag.String("url", "https://localhost:8473", "server address")
	caFile := flag.String("ca", "", "PEM file of the server's certificate authority (empty: the system's)")
	keyFile := flag.String("key-file", "", "file holding the room device key cgr_...")
	kind := flag.String("kind", "gateway", "people_counter, environment, camera or gateway")
	pupils := flag.Int("pupils", 24, "pupils in a lesson")
	interval := flag.Duration("interval", 10*time.Second, "time between readings")
	duration := flag.Duration("duration", 5*time.Minute, "how long to run")
	event := flag.String("event", "", "fall or unusual: one safety event at the start")
	flag.Parse()

	raw, err := os.ReadFile(*keyFile)
	if err != nil {
		fail("key: %v", err)
	}
	key := strings.TrimSpace(string(raw))
	client := &http.Client{Timeout: 15 * time.Second}
	if *caFile != "" {
		pem, err := os.ReadFile(*caFile)
		if err != nil {
			fail("ca: %v", err)
		}
		pool := x509.NewCertPool()
		if !pool.AppendCertsFromPEM(pem) {
			fail("ca: no certificate in %s", *caFile)
		}
		client.Transport = &http.Transport{TLSClientConfig: &tls.Config{RootCAs: pool, MinVersion: tls.VersionTLS12}}
	}
	counts := *kind != "environment"
	environment := *kind == "environment" || *kind == "gateway"
	r := &room{pupils: *pupils, co2: 450, temperature: 21}
	end := time.Now().Add(*duration)
	for first := true; time.Now().Before(end); first = false {
		people, entries, exits, temperature, humidity, co2, light := r.next()
		var body reading
		if counts {
			body.People, body.Entries, body.Exits = &people, &entries, &exits
		}
		if environment {
			body.Temperature, body.Humidity, body.CO2, body.Light = &temperature, &humidity, &co2, &light
		}
		if first && *event != "" {
			body.Event = *event
		}
		if err := send(client, *url, key, body); err != nil {
			fail("%v", err)
		}
		fmt.Printf("%s people %d (+%d −%d) %.1f °C %.1f %% CO2 %d ppm\n", time.Now().Format("15:04:05"), people,
			entries, exits, temperature, humidity, co2)
		time.Sleep(*interval)
	}
}

func send(client *http.Client, url, key string, body reading) error {
	data, _ := json.Marshal(body)
	req, err := http.NewRequest(http.MethodPut, strings.TrimRight(url, "/")+"/room-devices/v1/readings",
		bytes.NewReader(data))
	if err != nil {
		return err
	}
	req.Header.Set("Authorization", "Bearer "+key)
	req.Header.Set("Content-Type", "application/json")
	resp, err := client.Do(req)
	if err != nil {
		return err
	}
	defer resp.Body.Close()
	if resp.StatusCode != http.StatusNoContent {
		text, _ := io.ReadAll(io.LimitReader(resp.Body, 2000))
		return fmt.Errorf("reading refused: %s %s", resp.Status, text)
	}
	return nil
}

func fail(format string, args ...any) {
	fmt.Fprintf(os.Stderr, "classguard-roomsim: "+format+"\n", args...)
	os.Exit(1)
}
