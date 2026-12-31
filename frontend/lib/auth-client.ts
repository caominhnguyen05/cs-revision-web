import { createAuthClient } from "better-auth/react";

// Sign-in, sign-up and sign-out go through /api/auth so that Better Auth's
// rate limiter applies. Calling auth.api from a server action skips it.
export const authClient = createAuthClient({
  // The default checks the session again each time the browser tab gets focus.
  // Signing in or out in another tab is still picked up without it.
  sessionOptions: { refetchOnWindowFocus: false },
});
