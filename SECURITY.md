# Security

## Reporting a vulnerability

Please report security issues privately rather than in public Issues:

- GitHub: use **Security → Advisories → Report a vulnerability** on this repository, or
- Email the maintainer (see the repository owner's profile).

You should receive an acknowledgement within a few days and a plan within a week. Please do not
disclose the issue publicly until it is resolved.

## Supported versions

Only the latest release on `main` is supported. The project moves fast; if you run a fork, keep it
rebased.

## Security model worth knowing

- **Secrets are never in the repo.** Runtime secrets (JWT keys, storage/queue credentials, LLM keys)
  are injected via environment variables or a root-only store; `.env.example` documents the names.
- **Object storage is served through `/api/v1/files/**`.** This route is intentionally open
  (`permitAll`) and rate-limit-exempt so generated images and email links work without a session.
  Storage keys are opaque UUIDs, but treat uploaded/generated objects as *guess-resistant, not
  secret* — if you need strict privacy, front this route with authentication in your deployment.
- **The mock payment provider always reports invoices as paid.** It is the default when
  `BILLING_ENABLED` is unset and refuses to start under a production profile. Never enable real
  billing without a real `PaymentVerificationService` provider.
