## What and why

<!-- One or two sentences. Link the Trello card or user story (for example US28). -->

## How to check it

<!-- Steps a reviewer can follow, with the account to use. -->

## Checklist

- [ ] `mvn test` passes (the CI job "Backend tests" is green)
- [ ] The frontend builds (the CI job "Frontend build" is green)
- [ ] Screens work on desktop, tablet and phone widths
- [ ] New rules are covered by a test (permissions, validation, status changes)
- [ ] README / SRS updated if behaviour or settings changed
- [ ] No secrets in the diff (`.env`, passwords, tokens)
