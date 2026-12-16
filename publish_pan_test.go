package main

import (
	"crypto/sha256"
	"encoding/json"
	"fmt"
	"io"
	"net/http"
	"os"
	"path/filepath"
	"strings"
	"testing"
)

type panTestTransport func(*http.Request) (*http.Response, error)

func (f panTestTransport) RoundTrip(r *http.Request) (*http.Response, error) { return f(r) }

func TestPanStage(t *testing.T) {
	const apkData = "signed release apk bytes"
	const link = "https://pan.dagongren.tech/f/test/release.apk"
	cfg := &CloudreveCfg{Base: "https://pan.dagongren.tech", Email: "test@example.test", Password: "test-secret"}
	t.Setenv("CLOUDREVE_PASSWORD", "")
	m := UpdateManifest{
		VersionCode: 61, VersionName: "2.2.3", FileSize: int64(len(apkData)),
		SHA256: fmt.Sprintf("%x", sha256.Sum256([]byte(apkData))),
	}
	cases := []struct {
		name, downloadBody, directLink string
		status                         int
		fail, wantDownload             bool
	}{
		{"verified", apkData, link, 200, false, true},
		{"same-size different hash", strings.Repeat("x", len(apkData)), link, 200, true, true},
		{"truncated", apkData[:len(apkData)-1], link, 200, true, true},
		{"redirect", "", link, 302, true, true},
		{"foreign link", apkData, "https://github.com/download.apk", 200, true, false},
	}
	for _, tc := range cases {
		t.Run(tc.name, func(t *testing.T) {
			dir := t.TempDir()
			apk := filepath.Join(dir, "release.apk")
			candidate := filepath.Join(dir, "candidate", "shiguangschedule.json")
			if err := os.WriteFile(apk, []byte(apkData), 0600); err != nil {
				t.Fatal(err)
			}
			client := panClient()
			logins, uploads, downloads := 0, 0, 0
			client.Transport = panTestTransport(func(r *http.Request) (*http.Response, error) {
				if r.URL.Host != panHost || r.URL.Scheme != "https" {
					t.Fatalf("unexpected host: %s", r.URL)
				}
				status, body := 200, ""
				header := make(http.Header)
				switch r.Method + " " + r.URL.Path {
				case "POST /api/v4/session/token":
					logins++
					body = `{"code":0,"data":{"token":{"access_token":"test-token"}}}`
				case "PUT /api/v4/file/upload":
					var payload struct {
						URI         string `json:"uri"`
						ContentHash string `json:"content_hash"`
					}
					if r.Header.Get("Authorization") != "Bearer test-token" || json.NewDecoder(r.Body).Decode(&payload) != nil || payload.URI != "cloudreve://my/release-"+m.SHA256+".apk" || payload.ContentHash != m.SHA256 {
						t.Fatal("invalid upload target or authorization")
					}
					body = `{"code":0,"data":{"session_id":"session","storage_policy":{"type":"local"}}}`
				case "POST /api/v4/file/upload/session/0":
					uploads++
					got, err := io.ReadAll(r.Body)
					if err != nil || string(got) != apkData {
						t.Fatal("upload did not contain the expected APK")
					}
					body = `{"code":0}`
				case "PUT /api/v4/file/source":
					body = fmt.Sprintf(`{"code":0,"data":[{"link":%q}]}`, tc.directLink)
				case "GET /f/test/release.apk":
					downloads++
					if r.Header.Get("Authorization") != "" || r.Header.Get("Cookie") != "" {
						t.Fatal("public download used credentials")
					}
					status, body = tc.status, tc.downloadBody
					if status == 302 {
						header.Set("Location", "https://github.com/not-pan.apk")
					}
				default:
					t.Fatalf("unexpected request: %s %s", r.Method, r.URL)
				}
				return &http.Response{StatusCode: status, Header: header, Body: io.NopCloser(strings.NewReader(body))}, nil
			})
			// 校验失败时即便要求上线，也不能写入远端清单。
			err := stagePanAPK(client, cfg, apk, candidate, m, tc.fail)
			if (err != nil) != tc.fail {
				t.Fatalf("stagePanAPK error = %v, want error: %t", err, tc.fail)
			}
			if logins != 1 || uploads != 1 || (downloads == 1) != tc.wantDownload {
				t.Fatalf("unexpected sequence: logins=%d uploads=%d downloads=%d", logins, uploads, downloads)
			}
			if tc.fail {
				if _, err := os.Stat(candidate); !os.IsNotExist(err) {
					t.Fatalf("failure should not write a manifest: %v", err)
				}
				return
			}
			b, err := os.ReadFile(candidate)
			var got UpdateManifest
			if err != nil || json.Unmarshal(b, &got) != nil || got.DownloadURL != link || got.SHA256 != m.SHA256 || got.FileSize != m.FileSize {
				t.Fatalf("unexpected staged manifest: %s, read error: %v", b, err)
			}
			if err := stagePanAPK(client, cfg, apk, candidate, m, false); err != nil || logins != 1 || uploads != 1 || downloads != 2 {
				t.Fatalf("retry should reuse the verified download: %v; logins=%d uploads=%d downloads=%d", err, logins, uploads, downloads)
			}
		})
	}
}

func TestPanRejectsOtherConfiguredHosts(t *testing.T) {
	for _, base := range []string{"https://github.com", "http://pan.dagongren.tech", "https://pan.dagongren.tech.evil.example", "https://pan.dagongren.tech/other", "https://user@pan.dagongren.tech"} {
		if err := prepareViaPan(&CloudreveCfg{Base: base}, "does-not-exist", "", true, false); err == nil || !strings.Contains(err.Error(), "cloudreve.base") {
			t.Errorf("base = %q accepted: %v", base, err)
		}
	}
}

func TestPanManifest(t *testing.T) {
	controller, err := os.ReadFile("shared/src/androidMain/kotlin/com/xingheyuzhuan/shiguangschedule/tool/update/AndroidUpdateController.kt")
	if err != nil || !strings.Contains(string(controller), `manifestUrl = "`+panManifestURL+`"`) {
		t.Fatalf("Android and publisher must use the same manifest URL: %v", err)
	}
	t.Setenv("CLOUDREVE_PASSWORD", "")
	cfg := &CloudreveCfg{Base: "https://" + panHost, Email: "user@example.test", Password: "test", Dir: "apk"}
	m := UpdateManifest{VersionCode: 62, DownloadURL: cfg.Base + "/f/test/app.apk", ReleaseNotes: "更新说明"}
	for _, tc := range []struct {
		name                             string
		wantWrite, wantRead, wantSuccess bool
	}{
		{"success", true, true, true},
		{"wrong link", false, false, false},
		{"write refused", true, false, false},
		{"stale response", true, true, false},
	} {
		t.Run(tc.name, func(t *testing.T) {
			var written string
			read := false
			c := panClient()
			c.Transport = panTestTransport(func(r *http.Request) (*http.Response, error) {
				if !isPanURL(r.URL) {
					t.Fatalf("unexpected destination %s", r.URL)
				}
				var body string
				switch r.Method + " " + r.URL.Path {
				case "POST /api/v4/session/token":
					body = `{"code":0,"data":{"token":{"access_token":"token"}}}`
				case "PUT /api/v4/file/source":
					link := panManifestURL
					if tc.name == "wrong link" {
						link += ".other"
					}
					body = fmt.Sprintf(`{"code":0,"data":[{"link":%q}]}`, link)
				case "PUT /api/v4/file/content":
					if r.URL.Query().Get("uri") != "cloudreve://my/shiguangschedule.json" ||
						r.Header.Get("Authorization") != "Bearer token" || r.Header.Get("Content-Type") != "application/octet-stream" {
						t.Fatal("invalid manifest upload")
					}
					b, err := io.ReadAll(r.Body)
					var got UpdateManifest
					if err != nil || json.Unmarshal(b, &got) != nil || got != m {
						t.Fatal("unexpected manifest")
					}
					written = string(b)
					body = `{"code":0}`
					if tc.name == "write refused" {
						body = `{"code":40001}`
					}
				case "GET /f/lkeiv/shiguangschedule.json":
					if r.Header.Get("Authorization") != "" || r.Header.Get("Cookie") != "" {
						t.Fatal("public manifest request used credentials")
					}
					read = true
					body = written
					if tc.name == "stale response" {
						body = `{"versionCode":61}`
					}
				default:
					t.Fatalf("unexpected request %s %s", r.Method, r.URL)
				}
				return &http.Response{StatusCode: 200, Body: io.NopCloser(strings.NewReader(body))}, nil
			})
			err := publishPanManifest(c, cfg, m)
			if (err == nil) != tc.wantSuccess || (written != "") != tc.wantWrite || read != tc.wantRead {
				t.Fatalf("write=%t read=%t err=%v", written != "", read, err)
			}
		})
	}
}

func TestYun139StorageUploadAndDownload(t *testing.T) {
	const data = "APK content"
	const base = "https://pan.dagongren.tech/api/v4"
	const host = "hcyykj-eos-hhht5-01.eos.huhehaote-8.cmecloud.cn"
	const blob = "https://" + host + "/apk?signature=test"
	s := &crSessionData{SessionID: "sid", CallbackSecret: "callback", UploadURLs: []string{blob}, ChunkSize: yun139MinChunk}
	path := filepath.Join(t.TempDir(), "release.apk")
	if err := os.WriteFile(path, []byte(data), 0600); err != nil {
		t.Fatal(err)
	}
	checksum := fmt.Sprintf("%x", sha256.Sum256([]byte(data)))
	info, err := prepareYun139Upload(path, int64(len(data)), checksum)
	if err != nil || info.chunkSize != yun139MinChunk || info.contentHash != checksum || len(info.partHashes) != 0 {
		t.Fatalf("unexpected single part settings: %+v / %v", info, err)
	}
	c := panClient()
	calls := 0
	c.Transport = panTestTransport(func(r *http.Request) (*http.Response, error) {
		calls++
		header := make(http.Header)
		status, response := 200, ""
		switch calls {
		case 1:
			if r.Method != "PUT" || r.URL.String() != blob || r.ContentLength != int64(len(data)) || r.Header.Get("Authorization") != "" {
				t.Fatal("invalid signed request or leaked pan credential")
			}
			b, err := io.ReadAll(r.Body)
			if err != nil || string(b) != data {
				t.Fatal("invalid storage payload")
			}
		case 2:
			if r.Method != "GET" || r.URL.String() != base+"/callback/yun139/sid/callback" || r.Header.Get("Authorization") != "Bearer pan-token" {
				t.Fatal("invalid pan callback")
			}
			response = `{"code":0}`
		case 3:
			if r.Method != "GET" || r.URL.String() != "https://"+panHost+"/f/file.apk" {
				t.Fatal("invalid public request")
			}
			status = 302
			header.Set("Location", blob)
		case 4:
			if r.Method != "GET" || r.URL.String() != blob || r.Header.Get("Authorization") != "" || r.Header.Get("Cookie") != "" {
				t.Fatal("invalid redirected public request")
			}
			response = data
		default:
			t.Fatal("extra request")
		}
		return &http.Response{StatusCode: status, Header: header, Body: io.NopCloser(strings.NewReader(response))}, nil
	})
	if err := finishYun139Upload(c, base, "pan-token", s, info, path, int64(len(data))); err != nil {
		t.Fatal(err)
	}
	if err := verifyPanDownload(c, UpdateManifest{DownloadURL: "https://" + panHost + "/f/file.apk", FileSize: int64(len(data)), SHA256: checksum}); err != nil {
		t.Fatal(err)
	}
	if calls != 4 {
		t.Fatalf("got %d requests", calls)
	}
}
