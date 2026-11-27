# Defense prep — NutriScan

Likely examiner questions per phase, with short answers in plain words.

---

## Phase 0 — Test run

**Q: Why did you start with a "test run" instead of writing the app?**
A: The risky parts are outside my code: can the AI model read a Bulgarian label, can my iPhone reach my backend, can the app run without my laptop. If one of those fails, the whole plan changes, so I tested them first with small scripts before building on top of them.

**Q: Which Cloudflare models do you use, and why not Meta's Llama vision model?**
A: Vision: Google's Gemma 4 (`@cf/google/gemma-4-26b-a4b-it`). Text: Mistral Small 3.1. Speech: OpenAI Whisper large-v3-turbo. Meta's Llama 3.2/4 license does not give people living in the EU rights to the multimodal (image) models, and I live in Bulgaria. Text-only Llama would be fine, but I didn't need it. I picked from the live catalog, not from memory, because models get deprecated (LLaVA was deprecated on 20 Nov 2026).

**Q: How do you keep your API keys safe?**
A: They live only in a `.env` file on my PC (git-ignored, checked with `git check-ignore`) and later in the host's environment settings. `.env.example` lists only the names. The phone never gets the keys: it talks to my backend, and the backend calls Cloudflare and USDA. The Cloudflare token has only "Workers AI Read + Edit" on my account, so a leak can't touch anything else.

**Q: Why can't the app use `localhost` to reach the backend?**
A: On the phone, `localhost` is the phone itself. The app uses my PC's Wi-Fi IP during development (and the deployed URL later). Windows Firewall must allow port 8080 on the private network.

**Q: What is the free AI quota and how does it limit you?**
A: 10,000 "neurons" per day, reset at 00:00 UTC. After that, calls fail. One label scan costs very little (images are small and answers are short JSON), so normal use fits easily, but the app must show a clear error instead of crashing when the quota is gone.

**What I decided vs. what the AI wrote (Phase 0)**
- I decided: the whole plan and stack, skipping the voice test until Phase 6, the GitHub repo, which label to test with.
- I approved the AI's suggestions: the three models, creating the real backend/mobile folders right away.
- The AI wrote: `.gitignore`, `.env.example`, `scripts/test-vision.ps1`, `HelloController.java`, the Expo hello screen, and the first drafts of PROGRESS.md and this file.
