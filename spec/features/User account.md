# Account creation

As a user of the platform I want to be able to create an web account on the app. All my actions are later associated with this account. My key identifier is email. I want to be able to logout

Solution:
- Use ONLY email as a login factor
- The session is stored in a browser's cookie with 7 days JWT lifetime and wiped out on logout
- On localhost login happens through the script which give the sign in link. No real emails, no sign up pages are needed