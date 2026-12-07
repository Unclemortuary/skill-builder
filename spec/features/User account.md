# Account creation

As a user of the platform I want to be able to create an web account on the app. All my actions are later associated with this account. My key identifier is email. I want to be able to logout

Solution:
- Use ONLY email as a login factor
- The session is stored in a browser's cookie with 7 days JWT lifetime and wiped out on logout
- On localhost there should be a script that gives back the link to confirmation page with token. No need to send real emails from localhost
- Optional: OTP code is sent to the email and used to login