# Optional Telegram relay

[English](README.md) · [Русский](README.ru.md) · [简体中文](README.zh-CN.md)

[Back to Ryadom](../README.md)

This prototype serves one family and one device. Install Python 3.9+ and FFmpeg with AAC, libopus and libx264 support. Run the offline tests from the `relay` directory without accounts or network access.

```sh
python3 -B -m unittest -v
```

## Setup

1. Use a dedicated bot without a webhook or another `getUpdates` client. Each parent must open a private chat with the bot and tap Start. Verify both parents’ numeric Telegram IDs first. The bot only accepts the configured senders.
2. Use a private working directory. Provide `BOT_TOKEN`, `MOM_ID`, `DAD_ID` and `DEVICE_KEY` as environment variables. The device key must contain 64 random lowercase hexadecimal characters. Keep values out of source files and command lines. Run `python3 -B bridge.py`.
3. The HTTP listener binds to `127.0.0.1:8787` only. Set up an HTTPS reverse proxy with a dedicated hostname reachable only through the family VPN and a certificate trusted by Android. Preserve `/next`, `/ack/…` and `/out/…`. Limit requests to 12 MB, rate-limit traffic and disable logging of headers and bodies. Keep the HTTP port private. The proxy and VPN are separate services you supply.
4. Test with synthetic recordings. Check each parent’s chat and verify replies reach the right conversation on the phone. Telegram receives `voice` in Ogg/Opus and `video_note` in MP4. Review access to both parent accounts and the bot.
Forward `GET /check` through the proxy and rate-limit it. It requires the device key and calls `getMe` and `getChat` for the configured parents. A 204 response confirms the lookups only. Test delivery, phone numbers and calls separately.

## Privacy and limits

The phone sends recordings after confirmation. The server can read the content. Telegram bot chats use cloud storage without end-to-end encryption. The relay queues incoming notes in local SQLite until acknowledged or expired after 24 hours. Row deletion does not guarantee physical erasure.

Use an isolated test environment with CPU, disk and network limits, an up-to-date FFmpeg and encrypted storage. The relay skips forwarded messages, unsupported types, incoming notes over one minute and files over 12 MB. If delivery is uncertain, check the chat before retrying. Keep this prototype off the public internet.
