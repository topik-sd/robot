# BotControl Windows API Server

This folder contains the FastAPI server for the BotControl Android app. It is designed for the existing Windows robot at \`D:\ALGO_TRADER_PRO\forward_trading_engine_511.py\` and uses the robot's existing \`botcontrol_bridge.py\` JSON IPC files.

## 1. Prepare the server

Open PowerShell:

\`\`\`powershell
cd D:\ALGO_TRADER_PRO\BotControlServer
Copy-Item .env.example .env
notepad .env
\`\`\`

Set \`BOTCONTROL_TOKEN\` to a new long random secret. Do not upload \`.env\` to GitHub and do not share the token. The repository ignores \`.env\`.

Generate a token if needed:

\`\`\`powershell
[Convert]::ToBase64String((1..48 | ForEach-Object { Get-Random -Minimum 0 -Maximum 256 }))
\`\`\`

Paste the generated value after \`BOTCONTROL_TOKEN=\` in \`.env\`. Keep the other paths as shown unless your installation differs.

## 2. Install Python packages

Use the same Python 3.11 interpreter as the robot:

\`\`\`powershell
py -3.11 -m pip install fastapi "uvicorn[standard]" psutil pydantic MetaTrader5
\`\`\`

## 3. Start MT5 and API

1. Open MetaTrader 5 Desktop and sign in to the intended Monex Demo account.
2. Confirm the account is login \`1005777264\`, server \`Monex-Demo\`, currency \`USD\`.
3. Keep the robot stopped while testing the API.
4. Start the API from PowerShell:

\`\`\`powershell
cd D:\ALGO_TRADER_PRO\BotControlServer
uvicorn main:app --host 100.103.176.48 --port 8000
\`\`\`

Use the current Tailscale IPv4 address of the Windows laptop if it changes. Do not port-forward port 8000 to the public internet. Connect the Android app through the same Tailscale network.

## 4. Configure Android BotControl

- Server URL: \`http://100.103.176.48:8000\` (replace with the laptop's current Tailscale IP if different)
- Bearer token: the exact value of \`BOTCONTROL_TOKEN\` in \`.env\`

## 5. Safe test order

With the robot still stopped, test the Android connection and read-only panels first:

- Health
- Status
- Account
- Positions
- History
- Market

The app's market symbol \`XAUUSD\` is mapped to the broker's actual \`XAUUSD.m\`.

Only after those read-only panels are correct should START/PAUSE/RESUME/STOP be tested. STOP is sent through the robot bridge and is rejected if the robot heartbeat is stale, a previous command is unacknowledged, or the robot reports open positions.

Remote single-position close is now queued through the robot's JSON bridge. The API validates the live robot heartbeat, verifies that the ticket belongs to the configured robot magic number, and writes a CLOSE_POSITION command; the robot engine performs the actual close and reports the result in its status/log. The local robot installation must use a bridge that accepts CLOSE_POSITION and an engine version that handles that command. Do not test the close button until both local files are updated and the robot/server have been restarted.

Close All and Emergency remain disabled. The API does not directly send a close order from the server process.

## Important safety notes

- The API accepts only the exact Monex Demo login/server/currency configured in the server code.
- Keep the robot's own account validation and trading/risk logic unchanged.
- Do not run a second copy of the robot manually while using BotControl.
- If the API reports MT5 disconnected or the account guard fails, do not start the robot.
- Never commit \`.env\`, API tokens, account passwords, or private credentials.
