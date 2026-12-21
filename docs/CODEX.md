# Learning for Lunch in terminal Codex

Use a signed-in Codex CLI and Python 3.10 or newer on PATH. The tested engine environment is Windows PowerShell and Python 3.12. No second model, API key, game, voice app, dashboard, Claude installation or diagram renderer is needed for a text lesson. The terminal session itself interprets your answers.

## First playtest in a disposable folder

Open PowerShell at the root of the checked-out spanish-minecraft-mod branch. Run this once to make a private copy of the committed tutor with empty local defaults. It does not read your learner profile or switch branches.

```powershell
$trial = Join-Path $env:TEMP ("Lunch trial " + [guid]::NewGuid())
New-Item -ItemType Directory -Path $trial | Out-Null
$bundle = Join-Path $trial "source.zip"
git archive --format=zip -o $bundle HEAD AGENTS.md .gitignore scripts docs/SYSTEM.md docs/lfl-teach LEARNER.example.md learn.config.example.json
if ($LASTEXITCODE) { throw "Could not export tutor" }
Expand-Archive -LiteralPath $bundle -DestinationPath $trial
Set-Location -LiteralPath $trial
git init -q
Write-Host "Reopen this folder for the restart test" $trial
codex
```

Keep the printed folder path. Use normal Codex sign-in and workspace trust prompts if needed. Tell Codex **Teach me how discounts work. I always mix up what I save and what I pay.** Agree to a suitable plan. Give the final price instead of the saving. Ask for a small hint on the new example.

Close Codex while that question is open. In the same folder run `codex` again, without resuming the previous chat. Say **Continue my lesson.** Check that you get the same question. Answer in your own words. Ask **What should I review and why?** A correct answer after help should lead to an independent check. A quick aside should leave the open question intact.

For another subject try **$lfl-teach Teach me to order politely at a café in Spain.** This is text to type inside Codex. This checkout routes natural language and that explicit phrase through [AGENTS.md](../AGENTS.md) to [the teaching instructions](lfl-teach/SKILL.md). Native skill picker registration is pending. If you start an engineering task, lesson routing should stay out of the way.

## Everyday use

From the actual project root run `codex`. This uses the existing local configuration and learner files. Check your own `learn.config.json` before pointing the tutor at a shared notes vault. Without a config it uses local notes and state. A new topic can pause the previous one. Use **Pause my lesson**, **Continue my lesson**, **Review what's due**, **Show my progress** or **Reconsider my grade because …**. Local state survives closing the terminal. Keep one active tutor per profile.

Only share lesson material you are comfortable sending to your Codex session. The local engine writes questions, answers and feedback to notes, plus evidence and schedules to state. Keep personal notes, backups and custom folders out of Git. The optional exercise runner uses Bash, and C exercises also require GCC with OpenMP. See [verification and limits](LFL-PROGRESS.md).
