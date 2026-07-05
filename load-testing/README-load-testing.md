# Replime Backend Load Testing

This folder contains one JMeter load test plan for the backend. The plan keeps only one load test for each required flow:

| # | Thread group | What it tests | Data file |
|---|---|---|---|
| 1 | Public Browsing | Public chatbot/category browsing without login | none |
| 2 | Normal User Login | Regular user login throughput | `load-users.csv` |
| 3 | Admin Flow | Admin login plus `GET /users` | `admin-users.csv` |
| 4 | Influencer Flow | Influencer login plus chatbot management reads | `influencer-users.csv` |

## Files

| File | Purpose |
|---|---|
| `replime-load-test.jmx` | The JMeter test plan with the four load-test thread groups above. |
| `load-users.csv` | Regular user accounts for the normal login test. |
| `admin-users.csv` | Admin account for the admin flow. |
| `influencer-users.csv` | Influencer accounts for the influencer flow. These must be real verified influencer users before the flow can pass. |
| `seed-test-users.ps1` | Windows script to seed regular/admin test users. |
| `seed-test-users.sh` | Bash script to seed regular/admin test users. |
| `results.jtl` | Raw JMeter results from the last saved run, if present. |

## Setup

Start the backend and dependencies first. The default target is:

```text
http://localhost:8080/api/v1
```

Seed the regular and admin users:

```powershell
.\seed-test-users.ps1 -BaseUrl "http://localhost:8080/api/v1"
```

Or with Bash:

```bash
./seed-test-users.sh http://localhost:8080/api/v1
```

For the influencer flow, replace `influencer-users.csv` with real verified influencer accounts that already have chatbot data. Signup creates normal users only, so influencer users are not safely auto-seeded by these scripts.

## Run

```bash
jmeter -n -t replime-load-test.jmx \
  -JHOST=localhost -JPORT=8080 \
  -JPUBLIC_THREADS=50 -JAUTH_THREADS=30 -JADMIN_THREADS=3 -JINFLUENCER_THREADS=10 \
  -JRAMPUP=60 -JDURATION=600 \
  -l results.jtl -e -o report/
```

Useful properties:

| Property | Default | Meaning |
|---|---:|---|
| `HOST` | `localhost` | Target host |
| `PORT` | `8080` | Target port |
| `PROTOCOL` | `http` | HTTP scheme |
| `PUBLIC_THREADS` | `50` | Public browsing users |
| `AUTH_THREADS` | `30` | Normal login users |
| `ADMIN_THREADS` | `3` | Admin users |
| `INFLUENCER_THREADS` | `10` | Influencer users |
| `RAMPUP` | `60` | Seconds to ramp users up |
| `DURATION` | `600` | Seconds to run |

## Results Table

Latest analyzed run: `2026-07-02 15:11` to `2026-07-02 15:12` local time, with `4,145` total samples across all four groups.

| Thread group | Endpoints tested | Samples | Success | Errors | Error rate | Avg elapsed | p95 elapsed | p99 elapsed | Status |
|---|---|---:|---:|---:|---:|---:|---:|---:|---|
| Public Browsing | `GET /chatbots`, `GET /chatbot/categories` | 2706 | 2706 | 0 | 0.00% | 506.21 ms | 953 ms | 1367 ms | Healthy |
| Normal User Login | `POST /auth/login` | 1093 | 1093 | 0 | 0.00% | 610.21 ms | 1070 ms | 1511 ms | Healthy |
| Admin Flow | `POST /auth/login`, `GET /users` | 47 | 47 | 0 | 0.00% | 2935.79 ms | 5586 ms | 6036 ms | Slow but successful |
| Influencer Flow | `POST /auth/login`, `GET /influencer/chatbot`, `GET /influencer/chatbot/status`, `GET /influencer/chatbot/message-classes`, `GET /influencer/chatbot/videos` | 299 | 299 | 0 | 0.00% | 1081.36 ms | 2052 ms | 2758 ms | Healthy |

## Conclusion

All four flows completed without any request failures in this run. Replacing one influencer account appears to have fixed the authorization issue from the previous run.

The tradeoff is that this run is a bit slower overall than the previous one, especially on the admin and influencer paths. Even so, the key outcome is much better because the influencer flow is now functionally healthy instead of failing with `401` responses.

| Endpoint | 200 | 401 |
|---|---:|---:|
| `GET /influencer/chatbot` | 63 | 0 |
| `GET /influencer/chatbot/status` | 61 | 0 |
| `GET /influencer/chatbot/message-classes` | 57 | 0 |
| `GET /influencer/chatbot/videos` | 55 | 0 |

This suggests the replaced account was likely one of the invalid influencer test users, or it was missing the required influencer/chatbot state behind those endpoints.
