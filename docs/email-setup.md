# Setting up reminder emails

Pettis sends vaccination reminder emails through an email service's API. Brevo is the default because its free plan is enough for a demo. Resend and SendGrid also work (see the end of this page).

You need about 15 minutes. You don't need to change any code.

> **Keep your API key secret.** It only goes in `backend/.env` on your own computer. Never paste it into chat, a screenshot, a commit, `.env.example` or any doc. If it leaks, delete it in Brevo and create a new one.

## 1. Create a Brevo account

1. Go to <https://www.brevo.com> and sign up for the free plan.
2. Confirm your email address and finish the short profile questions.

## 2. Create an API key

1. In Brevo, open your account menu (top right) and choose **SMTP & API**.
2. Open the **API Keys** tab and click **Generate a new API key**.
3. Give it a name such as `pettis-local` and click **Generate**.
4. Copy the key straight away. It starts with `xkeysib-` and Brevo shows it only once. Keep it somewhere safe for step 4.

## 3. Add and verify a sender

Brevo only sends from addresses you have verified.

1. Open the account menu and choose **Senders, Domains & Dedicated IPs**, then the **Senders** tab.
2. Click **Add a sender**. Enter a name (for example `Pettis`) and an email address you can read.
3. Brevo emails that address a code or a link. Use it to verify the sender.
4. Check that the sender is listed as verified.

(Brevo sometimes renames these menus. If you can't find one, search Brevo's help for "API key" or "add a sender".)

## 4. Put the settings in `backend/.env`

Open `backend/.env` (create it by copying `backend/.env.example` if it doesn't exist) and set these four lines. The values below are **placeholders**. Replace them with your own.

```properties
EMAIL_PROVIDER=brevo
EMAIL_API_KEY=xkeysib-your-key-here
EMAIL_SENDER_EMAIL=you@example.com
EMAIL_SENDER_NAME=Pettis
```

- `EMAIL_SENDER_EMAIL` must be exactly the sender you verified in step 3.
- Spaces around the values are ignored.
- Don't put quotes around the values.

## 5. Restart the backend

The backend reads `.env` only when it starts. Stop it (Ctrl+C in its terminal, or the stop button in your IDE) and start it again the way you normally do.

In the backend's startup log, look for a line like:

```
Email service: provider=brevo, configured=true, senderEmailSet=true
```

If it says `configured=false`, go back to step 4. The log never shows the key.

## 6. Test it from the dashboard

1. Log in to Pettis and open **Vaccinations**.
2. The "Stay one step ahead" card should say **Brevo Email API Active**.
3. On a record that has a next due date, click **Send test reminder now**. The email goes to **your** login email address. The message under the button says either "Reminder sent to ..." or why it failed. The test button never marks the reminder as sent, so the real reminder still goes out on time.
4. Click **Run reminder check now**. This sends the real reminders for your records that are due (reminders on, due date within the "remind me N days before" window). Each one is sent only once per due date. Failed ones are tried again next time.

The backend also runs this check automatically every day at 08:00 (`REMINDER_CRON`, app timezone).

Can't find the email? Check your spam folder. In Brevo, **Transactional > Logs** (or **Statistics**) shows whether Brevo sent it.

## Troubleshooting

The dashboard and API show these messages. The backend log shows them too, never with the key.

| Message | What it means | What to do |
| --- | --- | --- |
| Email API key or sender email is not set | `EMAIL_API_KEY` or `EMAIL_SENDER_EMAIL` is empty, or the backend was not restarted. | Fill both in `backend/.env` and restart the backend. |
| EMAIL_PROVIDER "..." is not supported | Typo in `EMAIL_PROVIDER`. | Use `brevo`, `resend` or `sendgrid`. |
| API key rejected by Brevo (HTTP 401) | The key is wrong, deleted or incomplete. | Copy the key again or create a new one (step 2), then restart. |
| Brevo blocked this IP; add it under Security > Authorised IPs or disable IP blocking | Brevo only accepts API calls from approved IP addresses, and your computer's address is new to it. | In Brevo, open **Security > Authorised IPs** and add the IP from Brevo's alert email, or turn IP blocking off. Home internet IPs change often, so for a demo turning it off is easiest. |
| Sender email is not verified in Brevo | `EMAIL_SENDER_EMAIL` isn't a verified sender (or doesn't match exactly). | Verify it (step 3) or change `EMAIL_SENDER_EMAIL` to the verified address, then restart. |
| Could not reach Brevo | No internet, a firewall or proxy blocked it, or Brevo didn't answer within 8 seconds. | Check the connection and try again. |
| Brevo rate limit or daily quota reached | Too many emails. The free plan has a daily limit. | Wait and try again later (the limit resets daily). |
| Brevo account has no email credits left | The plan's credits are used up. | Wait for the reset or check your Brevo plan. |
| Brevo rejected the email (HTTP n): ... | Something else. The text after the colon is Brevo's own explanation. | Read Brevo's message. Check the backend log. |
| "No reminders are due right now." after Run reminder check | Nothing is in its reminder window, or it was already sent for that due date. | Use **Send test reminder now** to try a single email. |

With Resend or SendGrid the messages are the same, with that provider's name in place of "Brevo".

## Switching to Resend

1. Sign up at <https://resend.com>.
2. Go to **API Keys**, create a key with sending access and copy it (it starts with `re_`).
3. Go to **Domains**, add a domain you own and add the DNS records Resend shows, then wait until it's verified. Without a verified domain, Resend only lets you send test emails to your own account's address.
4. In `backend/.env`:

   ```properties
   EMAIL_PROVIDER=resend
   EMAIL_API_KEY=re_your-key-here
   EMAIL_SENDER_EMAIL=reminders@your-verified-domain.com
   EMAIL_SENDER_NAME=Pettis
   ```

5. Restart the backend and test as in step 6.

## Switching to SendGrid

1. Sign up at <https://sendgrid.com>.
2. Go to **Settings > API Keys** and create a key with at least **Mail Send** access. Copy it (it starts with `SG.`).
3. Go to **Settings > Sender Authentication** and either verify a **Single Sender** (one email address) or authenticate a domain.
4. In `backend/.env`:

   ```properties
   EMAIL_PROVIDER=sendgrid
   EMAIL_API_KEY=SG.your-key-here
   EMAIL_SENDER_EMAIL=you@example.com
   EMAIL_SENDER_NAME=Pettis
   ```

5. Restart the backend and test as in step 6.

## What Pettis sends (for reference)

| Provider | Request | Auth header |
| --- | --- | --- |
| Brevo | `POST https://api.brevo.com/v3/smtp/email` with `sender`, `to`, `subject`, `htmlContent` | `api-key: <key>` |
| Resend | `POST https://api.resend.com/emails` with `from` (`Name <email>`), `to`, `subject`, `html` | `Authorization: Bearer <key>` |
| SendGrid | `POST https://api.sendgrid.com/v3/mail/send` with `personalizations[].to`, `from`, `subject`, `content` | `Authorization: Bearer <key>` |
