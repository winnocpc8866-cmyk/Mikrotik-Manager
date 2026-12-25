# HK Speed Test (Android)

Kivy Android port of the supplied Tkinter HK Speed Test.

## Features
- Hong Kong, Singapore and Tokyo Leaseweb endpoints
- TCP connection latency estimate and jitter
- Multi-connection download throughput test
- Live Mbps, peak, graph, progress and data usage
- Last three test results stored in app-private storage

## Build with GitHub Actions
The repository workflow `.github/workflows/hk-speed-test.yml` builds a debug APK when files in this folder change, or when manually dispatched.

Open **Actions → HK Speed Test Android APK → latest run → Artifacts** and download `HK-Speed-Test-debug`.

## Notes
The latency value is a TCP connect-time estimate, not ICMP ping. Actual throughput depends on the selected server, route, and whether the endpoint accepts the test file request. Use a trusted network; the test can consume substantial mobile data.
