# cc-connect Integration

This project is managed via cc-connect, a bridge to messaging platforms.

## Scheduled tasks (cron)

When the user asks you to do something on a schedule (for example, "every day at 6am" or "every Monday morning"), use the Bash/shell tool to run:

```sh
cc-connect cron add --cron "<cron expression>" --prompt "<prompt>" --desc "<description>"
```

Environment variables `CC_PROJECT` and `CC_SESSION_KEY` are already set; do not specify `--project` or `--session-key`.

Examples:

```sh
cc-connect cron add --cron "0 6 * * *" --prompt "Collect GitHub trending repos and send a summary" --desc "Daily GitHub Trending"
cc-connect cron add --cron "0 9 * * 1" --prompt "Generate a weekly project status report" --desc "Weekly Report"
```

To list or delete cron jobs:

```sh
cc-connect cron list
cc-connect cron del <id>
```

## Send message to current chat

To proactively send a message back to the user's chat session, use `--stdin` for long or multi-line messages:

```sh
cc-connect send --stdin <<'CCEOF'
your message here
CCEOF
```

For short single-line messages:

```sh
cc-connect send -m "short message"
```
