# Deploying SceneSense for free: Vercel, Render and MongoDB Atlas

This guide puts the web app on Vercel, the API on Render and the database on MongoDB Atlas, all on free plans ([ADR-0008](adr/0008-free-tier-hosting.md)). OpenAI usage is the one cost: every scene analysis is billed to your API key.

```
phone browser ──HTTPS──▶ Vercel (Next.js)
                           │ /api/* forwarded, with the shared secret header
                           ▼
                         Render (Spring Boot API) ──▶ MongoDB Atlas M0
                           │
                           └──▶ OpenAI Responses API
```

You need:
- free accounts on [MongoDB Atlas](https://www.mongodb.com/cloud/atlas), [Render](https://render.com) and [Vercel](https://vercel.com), each signed in with GitHub so they can see this repository;
- an OpenAI API key and a vision model id;
- `openssl` locally, for the JWT keys.

Do the steps in order. The Render URL is needed by Vercel, and the secret Render generates is needed by Vercel too.

## 1. MongoDB Atlas

1. **Create a free cluster.** Choose **M0** and **AWS**, in the region nearest to the API: **Singapore (ap-southeast-1)** matches the `region: singapore` in `render.yaml`.
   - If Atlas doesn't offer M0 in Singapore, pick the nearest region it does offer, such as Mumbai (ap-south-1).
   - Render can't change a service's region after creation, so if you want a different Render region (`oregon`, `ohio`, `virginia`, `frankfurt`), change `region` in `render.yaml` **before** step 3, and choose a nearby Atlas region.
2. **Add a database user** under *Database Access*.
   - Use a long generated password.
   - Give it *Read and write to any database*, or a custom role limited to the `scenesense` database.
3. **Allow Render under Network Access.**
   - Render's outbound addresses are on the service's *Connect → Outbound* tab, which exists only once the service is created in step 3.
   - Until then, add `0.0.0.0/0`. The database still requires the user's password.
   - Replace it with Render's addresses after step 3.
4. **Copy the connection string** under *Connect → Drivers*. It looks like:
   ```
   mongodb+srv://<user>:<password>@<cluster>.mongodb.net/?retryWrites=true&w=majority&appName=<name>
   ```
   Put the password in, URL-encoded if it contains characters such as `@`, `:` or `/`. This is `MONGODB_URI`.

## 2. JWT signing keys

```bash
make jwt-keys            # writes secrets/jwt-private.pem and secrets/jwt-public.pem (git-ignored)
```

Each key can be pasted into Render as it is, line breaks and all. To make a single line instead, run:

```bash
awk 'NF {printf "%s\\n", $0}' secrets/jwt-private.pem; echo
awk 'NF {printf "%s\\n", $0}' secrets/jwt-public.pem; echo
```

The API accepts either form. Keep the files private, and never commit them or paste them anywhere public.

## 3. Render (API)

1. In Render, choose **New → Blueprint** and connect this repository. Render reads `render.yaml` from the repository root.
2. Render asks for the values marked `sync: false`:

   | Variable | Value |
   |---|---|
   | `MONGODB_URI` | The Atlas connection string from step 1 |
   | `JWT_PRIVATE_KEY` | Contents of `secrets/jwt-private.pem` |
   | `JWT_PUBLIC_KEY` | Contents of `secrets/jwt-public.pem` |
   | `OPENAI_API_KEY` | Your OpenAI key |
   | `OPENAI_MODEL` | A vision model with Structured Outputs, the same id you use locally |

   The rest is set in `render.yaml`:
   - `SPRING_PROFILES_ACTIVE=prod`, `PORT`, `MONGODB_DATABASE`;
   - `OPENAI_TIMEOUT=30s` and `OPENAI_MAX_RETRIES=2`, which keep analyses within Vercel's 120 s;
   - `JAVA_TOOL_OPTIONS`, sized for 512 MB;
   - `PROXY_SHARED_SECRET`, which Render generates.

3. **Wait for the first deploy** (several minutes, since Render builds the Docker image). Then open `https://<service>.onrender.com/actuator/health/liveness`; it should show `{"status":"UP"}`.
   - The `prod` profile refuses to start if a key, the model or the JWT keys are missing. The startup log names what's missing, never the values.
   - An unreachable database also stops startup.
4. **Required: put the service URL in `frontend/vercel.json`, and merge it before step 4.** Copy the URL from the service page; Render adds a suffix when a name is taken, so it may not be `scenesense-api.onrender.com`. Replace `set-your-render-service-url.invalid` in `dest` with that host, for example `"dest": "https://scenesense-api-ab12.onrender.com/api/$1"`.
   - The committed placeholder can never resolve, so `/api` fails until you do this.
   - Never point `dest` at a URL you haven't checked is yours: Vercel would send every password and the shared secret there.
5. **Copy `PROXY_SHARED_SECRET`** from the service's *Environment* tab. You'll need it in step 4.
6. **Back in Atlas,** replace `0.0.0.0/0` with the addresses on the service's *Connect → Outbound* tab.

**Optional variables:**
- `OPENAI_PRICE_INPUT_PER_MILLION_USD` and `OPENAI_PRICE_OUTPUT_PER_MILLION_USD`: cost estimates in the usage records.
- `SCENESENSE_REGISTRATION_ENABLED=false`: see §6.

Later pushes to `main` deploy automatically once GitHub CI has passed (`autoDeployTrigger: checksPass`), and only when `backend/` or `render.yaml` changed.

## 4. Vercel (web app)

1. In Vercel, choose **Add New → Project** and import this repository.
2. Set **Root Directory** to `frontend`. Vercel detects Next.js. Set the Node.js version to **22.x** under *Settings → Build and Deployment* if it isn't already.
3. Set these **environment variables**, for the **Production** environment only:

   | Variable | Value |
   |---|---|
   | `ORIGIN_SECRET` | The `PROXY_SHARED_SECRET` value from Render |
   | `NEXT_PUBLIC_APP_ENV` | `production` |
   | `NEXT_PUBLIC_APP_NAME` | `SceneSense` |

   Don't set `API_PROXY_TARGET`. That turns on the local development proxy; on Vercel, `frontend/vercel.json` forwards `/api/*` instead.

4. **Deploy.**

**Preview deployments:** previews for branches and pull requests forward `/api` to the same Render API. Without `ORIGIN_SECRET` in the Preview environment, the API refuses them (403), which keeps previews away from production data. Add the secret to Preview too only if you want previews to work against production.

## 5. Check the deployment

1. **Sign-up and sign-in.** Open the Vercel URL on your phone, create an account and sign in. This shows that Vercel forwards `/api` and that the secret header arrives. If every API call fails with "Access denied", the two secrets don't match.
2. **Direct access is refused.** Run:
   ```bash
   curl -i -X POST https://<service>.onrender.com/api/v1/auth/login \
     -H 'Content-Type: application/json' -d '{"email":"a@example.com","password":"x"}'
   ```
   The answer should be `403` with `"code":"ACCESS_DENIED"`.
3. **Client addresses.** Per-IP rate limits must see each visitor's own address, not Vercel's.
   1. In Render, add `LOGGING_LEVEL_COM_SCENESENSE_COMMON_WEB=DEBUG` to the environment. Render redeploys.
   2. Sign in through the Vercel URL, then look in Render's logs for `Trusted proxy request: using <address>`. It should be your public IP address; search "what is my IP" to compare. The line also shows the other candidate headers.
   3. Check that a visitor can't fake it:
      ```bash
      curl -s -o /dev/null -X POST https://<vercel-app>.vercel.app/api/v1/auth/login \
        -H 'x-real-ip: 1.1.1.1' -H 'x-forwarded-for: 2.2.2.2' -H 'x-vercel-forwarded-for: 3.3.3.3' \
        -H 'Content-Type: application/json' -d '{"email":"a@example.com","password":"x"}'
      ```
      The `using` address in the log must be your real one, never `1.1.1.1`, `2.2.2.2` or `3.3.3.3`.
   4. If the address shown is Vercel's, or the fake one, but another header in the log line has your real address, set `PROXY_CLIENT_IP_HEADER` to that header's name, for example `x-vercel-forwarded-for`. Then repeat these checks.
   5. **Remove the debug variable afterwards.** It writes IP addresses to the logs.
4. **Scene analysis.** Capture and analyse a scene. The first analysis after the API has slept can be slow, because the API has to start first (§7).

## 6. Before sharing the link

Anyone who finds the URL can register, and each account can run 30 analyses an hour on your OpenAI key. If the app is just for you:
1. Create your account first.
2. Then set `SCENESENSE_REGISTRATION_ENABLED=false` on Render.
3. Also set a monthly budget limit in your OpenAI account.

## 6a. Optional: Atlas Vector Search for the Learning Centre

The Learning Centre searches in memory by default, which is plenty for the 76 guide passages. To search in Atlas instead (PHASE-6-PLAN step 6d):

1. In Render, set `KNOWLEDGE_RETRIEVER=atlas` and redeploy.
2. At startup the API creates two search indexes on `knowledge_chunks`, `knowledge_vector` and `knowledge_text`, if they're missing. Check them in Atlas under **Search & Vector Search**; they should show *Ready* within a minute. The free M0 tier allows three such indexes.
3. Until they're ready, searches are answered from memory. A warning, "Atlas search failed; answering from memory", appears in the Render log; it should stop once they're ready.

To go back, set `KNOWLEDGE_RETRIEVER=memory`. The indexes can stay, or be deleted in Atlas.

## 7. Free-plan behaviour

- **Cold starts.** The API sleeps after 15 minutes without requests, and the next request waits while it starts.
  - On 0.1 CPU that can take a long time; it hasn't been measured on Render yet.
  - If it takes more than 120 s, Vercel answers 504; reloading the page then works.
  - Open the app and sign in before analysing a scene, so the wake-up isn't spent inside an analysis.
- **Analysis timeout.** `OPENAI_TIMEOUT=30s` with 2 retries allows 3 short attempts (about 110 s in the worst case). A read timeout isn't retried (ADR-0007), so a single OpenAI answer slower than 30 s fails. If analyses fail that way, use `OPENAI_TIMEOUT=45s` with `OPENAI_MAX_RETRIES=1` instead: about 100 s in the worst case, and more time for one slow answer.
- **Rate limits** reset whenever the API sleeps or redeploys (they're kept in memory).
- **Plan limits:**
  - Render's free instance hours are monthly;
  - Atlas M0 holds 512 MB;
  - Vercel Hobby is for non-commercial use.

  Check each provider's current terms.

**Deleted history and backups.** Deleting an analysis or all history (Phase 7) removes it from the database at once. Whether copies remain in backups depends on the backup settings of the Atlas tier in use; check them in Atlas and state the result in the privacy notice before a public launch.

## 8. Troubleshooting

| Symptom | Likely cause |
|---|---|
| Render build fails at `RUN --mount=type=cache` | Render builds with BuildKit, so this should work. If it doesn't, remove the two `--mount=...` options from `backend/Dockerfile`; they only speed up builds |
| Render shows "out of memory" or the service restarts | Lower `-Xmx256m` in `JAVA_TOOL_OPTIONS` to `-Xmx224m` |
| Startup log: `Unsafe production configuration: ...` | A required variable is missing; the message names it |
| Startup fails with a MongoDB timeout or authentication error | `MONGODB_URI` is wrong, the password isn't URL-encoded, or Atlas *Network Access* doesn't include Render's outbound addresses |
| Vercel build or deploy rejects `vercel.json` | `routes` may conflict with project settings. Remove `vercel.json`, set `API_PROXY_TARGET=https://<service>.onrender.com` in Vercel, and leave `PROXY_SHARED_SECRET` empty on Render. This mode is less secure: the API can be called directly, and all users share Vercel's address for rate limits. |
| Every API call: 403 "Access denied" | `ORIGIN_SECRET` on Vercel doesn't match `PROXY_SHARED_SECRET` on Render, or isn't set for this environment |
| First request after a quiet spell: 504 | The API was asleep and took longer than Vercel's 120 s to start (§7). Reload |
| Analysis fails after about 2 minutes (504) | The request also woke the API from sleep (§7), or OpenAI was slow on every attempt. Try again |
| Analysis fails with "timed out" after about 30 s | One OpenAI answer took longer than `OPENAI_TIMEOUT`; see "Analysis timeout" in §7 |

## Moving to AWS later

Only the infrastructure changes:
- CloudFront takes over the `/api` routing;
- leave `PROXY_SHARED_SECRET` empty, which disables the proxy check;
- secrets move to AWS Secrets Manager.

See the roadmap's Phase 1b.
