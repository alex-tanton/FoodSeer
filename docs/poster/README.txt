FOODSEER — TEAM 11 PROJECT POSTER

Deliverables
  foodseer-poster.pdf     One-page, US Letter (612 x 792 pt), searchable/tagged PDF.
  foodseer-poster.png     2x preview of the same layout.
  poster.html            Editable layout and feature/milestone copy.
  poster-data.json       Team names, URLs, provenance and evidence scope.
  assets/                Real demo UI excerpts, fonts, stack icons and QR codes.
  evidence/              Reproduced benchmark reports and verification summary.

Replace the video placeholder
  Set "walkthrough" in poster-data.json to your team's HTTPS video URL, then
  render again. The script generates the third QR and prints the URL below it.
  Leave it null to retain the explicitly requested URL/QR placeholder.
  The final walkthrough must run 2–5 minutes. Do not reuse the inherited Group 5
  Vimeo video: it belongs to the prior team and runs 5 minutes 11 seconds.

Render (from this directory)
  npm ci
  npx playwright install chromium
  npm run render

  Or use an already-installed Chrome:
  CHROME_PATH=/path/to/google-chrome npm run render

The renderer checks fixed Letter dimensions, overflowing sections and missing
images. Use pdfinfo foodseer-poster.pdf to independently confirm one Letter page.
QR codes use real HTTPS URLs and include a four-module white quiet zone.

Refresh screenshots (optional)
  Run scripts/group-demo.sh from the repository root. This uses the shared demo
  profile, local frontend on :3000, and backend on :8080. Once ready, run:
  npm run capture
  npm run render
  No app servers are needed to render using the already included screenshots.

Attribution and content
  The source tree was checked against the inherited parent at fork point
  9bde2b8. Six additions are linked to their merged PRs (#4, #5, #18, #20, #22,
  #23). The inherited quiz/chat, fitness calorie tracking, pantry pairing and
  allergy trace-back are credited separately rather than claimed as new work.
  The original repository and the immediate parent are credited on the poster.

  All five full names were provided by the team. The forum is the public Team 11
  Project 3 discussion, accessible without private group membership.

  Benchmark gains are explicitly labeled simulation results. The 403 backend
  checks are a focused audit/rescue/surplus subset, not the entire backend suite.
  The 143 frontend tests cover 19 Jest suites. Neither number is a count of tests
  newly added by this team. See poster-data.json and evidence/ for details.

Rubric coverage
  One standard PDF page; group number; five names; why/what/benefit mission;
  stakeholder roles; repository and forum QR codes with printed URLs; explicitly
  requested walkthrough placeholder; six stack icons; three actual UI excerpts;
  three Before, three Now and three Future milestones with implementation paths;
  inherited-versus-added attribution and measured verification evidence.

  The source rubric was written for Project 1b. This Project 3 poster keeps its
  required structure while identifying Now as delivered work and Future as the
  proposed next version. The walkthrough placeholder must be replaced before
  submission to satisfy the rubric's third working QR-code requirement.

  Requirements: https://github.com/txt/se26f/blob/main/docs/submit/1/poster.md
  Font/icon licenses and source attribution are included under assets/.
