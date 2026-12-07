# Account creation

As a user of the platform I want to be able to create an web account on the app. All my actions are later associated with this account. My key identifier is email. I want to be able to logout

Solution:
- Use ONLY email as a login factor
- OTP code is sent to the email and used to login
- The session is stored in a browser's cookie with 6 month TTL and wiped out on logout

Edge cases: