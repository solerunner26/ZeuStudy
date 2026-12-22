# Canonical instructions for every coding assistant

Read handover.md, constraint.md and decision.md first. Use roadmap.md to select one ticket and models.md to record responsibility. Never infer a larger mandate from a milestone heading.

## Discovery at future scaffold
Only during an authorized scaffold, copy this block into root AGENTS.md. For clients without discovery paste it into session instructions. Keep all rules here to avoid drift.

```markdown
# ZeuStudy-Rebuild
Read ./codex.md in full before planning or editing. Follow its read order and scope gates.
If unavailable or inconsistent with the requested ticket, stop the affected work and report the conflict.
```

## Work loop
1. Restate one user-visible outcome, baseline, exact path list, protected areas, checks and rollback. Record a proposal per DIFFS.md. If another feature is needed, separate it.
2. Before editing inspect status and the relevant contracts. Preserve unrelated staged, dirty and untracked files. Prove the failure or desired behavior with a synthetic case.
3. Implement the smallest vertical slice. Keep domain rules pure, time and randomness injectable, transactions explicit and UI state unidirectional. Keep blocking work off the UI thread. Avoid broad formatting and opportunistic upgrades.
4. Inspect the full diff including generated output and newly created files. Run applicable Checklist.md gates. Record exact commands, results, limitations and evidence. Update handover.md within declared scope. Never classify screenshots as proof of persistence.
5. Stop on permission expansion, ambiguous scoring, unverified content or secrets. Describe the precise blocked step and finish independent checks.

## Proposed styling contract
- Use named surface, onSurface, accent, success, warning and error tokens with light and dark pairs. Keep exam identity and theme replaceable. Use text plus icon for verdicts. Target 4.5:1 normal text and 3:1 large text and essential controls. Check both themes.
- Use a 4 dp spacing grid, 16 dp compact page gutters and at least 48 by 48 dp interactive targets. Use scalable sp type and wrapping labels. At 200% text size stack controls instead of clipping. No fixed-height question cards. Respect system bars, display cutouts and keyboard.
- One primary action per decision. Use the exact resource labels from architecture.md. Store visible text, spoken labels, dates and plurals in resources. Avoid concatenated translations. Test long English and Hindi samples, mixed digits and mathematical signs. Never truncate a negative sign.
- Make the entire option row one radio target with selected state and position. Decorative icons stay silent. Announce saved verdict once. Move focus to the next stem after advance. On validation focus the first invalid field and preserve input. Support keyboard and switch navigation in reading order.
- Dialogs name the affected item and consequence. Give explicit action and “Cancel”. Start focus on safe action for destructive choices, contain focus and restore it to the launcher. Back dismisses safely. Avoid dialogs for routine success.
- Loading disables duplicate submissions and labels progress. Keep content visible during refresh. An empty state explains why and offers one recovery. Errors distinguish storage, denied access and unavailable content without raw exception strings. Respect reduced motion. Timers never auto-advance questions.

## Review checklist
- [ ] Resource scan finds no hardcoded user text. Previews cover compact, wide, dark, enlarged text and keyboard.
- [ ] TalkBack reads options and feedback once. Focus returns after cancellation. Primary action remains reachable.
- [ ] Each state has a deterministic exit. Duplicate actions, rotation and process restart preserve ownership.
- [ ] Comments explain why an invariant exists, for example why a revision remains pinned. Remove stale comments, unreachable branches and speculative abstractions.
- [ ] Diff, tests, privacy review and remaining gaps are recorded. Empty boxes are pending, never implicit passes.