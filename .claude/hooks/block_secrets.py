#!/usr/bin/env python3
"""PreToolUse hook: keeps Claude away from this project's secrets.

Secrets here are app/google-services.json (the Firebase API key, once leaked to the public repo),
the Play upload keystore (*.jks, *.keystore, *.p12, *.pfx), .env files, service account JSON and
the UPLOAD_* signing passwords. The hook denies:
  - Read/Edit/Write/NotebookEdit/Grep on a secret file;
  - a shell command that names one (cat, cp, base64, git add -f, ...) or prints the passwords;
  - git commit with a secret staged, and git push of a local commit that contains one.
It allows deleting a secret (rm), checking it exists (ls, test), and writing the dummy
google-services.json that cloud sessions and CI use (project_id "placeholder"), unless a real one
is already there.

Input: the hook JSON on stdin. Output: a "deny" decision as JSON, or nothing to let the call run.
A bug in this script must not block all work, so an unexpected error lets the call run with a warning.
"""
import json
import os
import re
import subprocess
import sys

SECRET_NAME = re.compile(
    r"""(?ix)
    (?:^|(?<=[\s/'"=:(]))           # start of a word or path segment
    (?:
        google-services\.json
      | GoogleService-Info\.plist
      | [\w.-]*\.(?:jks|keystore|p12|pfx)
      | \.env(?:\.(?!example\b|sample\b|template\b)[\w-]+)?
      | [\w.-]*service[-_]?account[\w.-]*\.json
    )
    (?=$|[\s'";|&)<>])
    """
)
PASSWORD_VARS = re.compile(r"\b(?:UPLOAD_KEYSTORE_PASSWORD|UPLOAD_KEY_PASSWORD)\b")
PLACEHOLDER = re.compile(r'"project_id"\s*:\s*"placeholder"')
SEGMENT_SPLIT = re.compile(r"&&|\|\||;|\||\n")
HARMLESS_COMMANDS = {"rm", "ls", "test", "[", "[["}

FILE_TOOLS = {"Read", "Edit", "Write", "MultiEdit", "NotebookEdit"}


def deny(reason):
    print(json.dumps({
        "hookSpecificOutput": {
            "hookEventName": "PreToolUse",
            "permissionDecision": "deny",
            "permissionDecisionReason": "Blocked by .claude/hooks/block_secrets.py: " + reason,
        }
    }))
    sys.exit(0)


def is_secret_path(path):
    return bool(path) and bool(SECRET_NAME.search(os.path.basename(path.rstrip("/"))))


def project_dir():
    return os.environ.get("CLAUDE_PROJECT_DIR") or os.getcwd()


def real_config_exists(path):
    """True if a google-services.json is there and isn't the placeholder: never overwrite it."""
    if not os.path.isabs(path):
        path = os.path.join(project_dir(), path)
    try:
        with open(path, encoding="utf-8", errors="replace") as f:
            return not PLACEHOLDER.search(f.read())
    except OSError:
        return False


def check_file_tool(tool, tool_input):
    path = tool_input.get("file_path") or tool_input.get("notebook_path") or ""
    if not is_secret_path(path):
        return
    if (tool == "Write" and os.path.basename(path) == "google-services.json"
            and PLACEHOLDER.search(tool_input.get("content", "")) and not real_config_exists(path)):
        return  # the dummy config for builds; nothing real is read or replaced
    deny(f"{path} holds a secret. Claude never reads or edits it; ask the owner to change it by hand.")


def git(*args):
    out = subprocess.run(["git", *args], cwd=project_dir(), capture_output=True, text=True, timeout=20)
    return out.stdout.splitlines() if out.returncode == 0 else []


def check_git(command):
    if re.search(r"\bgit\b[^\n;&|]*\bcommit\b", command):
        staged = [p for p in git("diff", "--cached", "--name-only") if is_secret_path(p)]
        if re.search(r"\bcommit\b[^\n;&|]*\s-(?:a|-all)\b|\s-[a-z]*a[a-z]*m\b", command):
            staged += [p for p in git("diff", "--name-only") if is_secret_path(p)]
        if staged:
            deny("these secret files would be committed: " + ", ".join(sorted(set(staged)))
                 + ". Unstage them (git restore --staged <file>) and keep them out of git.")
    if re.search(r"\bgit\b[^\n;&|]*\bpush\b", command):
        unpushed = [p for p in git("log", "--branches", "--not", "--remotes", "--name-only", "--format=")
                    if is_secret_path(p)]
        if unpushed:
            deny("a local commit that hasn't been pushed contains a secret file: "
                 + ", ".join(sorted(set(unpushed))) + ". Remove it from history before pushing.")


def check_bash(command):
    if PASSWORD_VARS.search(command):
        deny("the command names a signing password variable. Gradle reads it from the environment; "
             "Claude never prints, copies or sets it.")
    for segment in SEGMENT_SPLIT.split(command):
        words = segment.strip().split()
        if not words:
            continue
        if words[0] in ("printenv", "env", "set", "export") and len(words) == 1:
            deny(f"`{words[0]}` on its own prints every environment variable, signing passwords included. "
                 "Ask for the one variable you need, by name.")
    check_git(command)

    if not SECRET_NAME.search(command):
        return
    # Writing the placeholder config is the one write allowed, and only over nothing real.
    if PLACEHOLDER.search(command):
        targets = re.findall(r">\s*['\"]?([^\s'\";|&]*google-services\.json)", command)
        if targets and not any(real_config_exists(t) for t in targets):
            return
    for segment in SEGMENT_SPLIT.split(command):
        if not SECRET_NAME.search(segment):
            continue
        words = segment.strip().split()
        while words and re.match(r"^\w+=", words[0]):  # FOO=bar cmd
            words.pop(0)
        # rm/ls/test are fine unless they also redirect into or out of a file (2>&1 and
        # >/dev/null only move output around).
        redirects = re.sub(r"\d*>&\d+|\d*>\s*/dev/null", "", segment)
        if words and words[0] in HARMLESS_COMMANDS and not re.search(r"[<>]", redirects):
            continue
        deny("the command names a secret file (google-services.json, a keystore, .env or a service "
             "account key). Claude may delete one or check it exists, nothing else. To search the "
             "docs for the name, leave out the extension (e.g. \"google-services\").")


def main():
    try:
        event = json.load(sys.stdin)
    except ValueError:
        return
    tool = event.get("tool_name", "")
    tool_input = event.get("tool_input") or {}
    if tool in FILE_TOOLS:
        check_file_tool(tool, tool_input)
    elif tool == "Grep":
        if is_secret_path(tool_input.get("path", "")) or SECRET_NAME.search(tool_input.get("glob", "") or ""):
            deny("Grep would read a secret file.")
    elif tool == "Bash":
        check_bash(tool_input.get("command", ""))


if __name__ == "__main__":
    try:
        main()
    except SystemExit:
        raise
    except Exception as e:  # never block all work because of a bug here
        print(json.dumps({"systemMessage": f"block_secrets.py failed ({e}); the call was not checked."}))
