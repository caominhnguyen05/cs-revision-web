// Loaded into the test server before the app. Answers the server's requests to
// Google and GitHub, so sign-in can be tested without real accounts. The
// "authorization code" is the student's profile as base64url JSON.
const realFetch = globalThis.fetch;

const encode = (value) =>
  Buffer.from(JSON.stringify(value)).toString("base64url");
const decode = (code) => JSON.parse(Buffer.from(code, "base64url").toString());

const tokens = (code) => ({
  access_token: code,
  token_type: "bearer",
  scope: "email",
});

const replies = {
  "https://github.com/login/oauth/access_token": ({ code }) => tokens(code),
  "https://api.github.com/user": ({ profile }) => ({
    id: profile.id,
    login: profile.name,
    name: profile.name,
    email: profile.email,
  }),
  "https://api.github.com/user/emails": ({ profile }) => [
    { email: profile.email, primary: true, verified: profile.verified },
  ],
  "https://oauth2.googleapis.com/token": ({ code, profile }) => ({
    ...tokens(code),
    expires_in: 3600,
    id_token: [
      encode({ alg: "none" }),
      encode({
        sub: profile.id,
        name: profile.name,
        email: profile.email,
        email_verified: profile.verified,
      }),
      "unsigned",
    ].join("."),
  }),
};

globalThis.fetch = async (input, init) => {
  const request = new Request(input, init);
  const reply = replies[request.url];
  if (!reply) return realFetch(input, init);

  const code =
    request.headers.get("authorization")?.replace("Bearer ", "") ??
    new URLSearchParams(await request.text()).get("code");
  return Response.json(reply({ code, profile: decode(code) }));
};
