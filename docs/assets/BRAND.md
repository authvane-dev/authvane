# Authvane Brand Identity

This folder holds the Authvane identity set. The mark is a shield with a four-point vane (compass star) at its centre: the shield stands for protection, the vane for direction, and the core dot for the cryptographic key at the heart of every token.

![Authvane brand sheet](authvane-brand-sheet.png)

## Files

1. `authvane-logo.svg` (Scalable Vector Graphics): primary mark in full colour, transparent background. Works on both dark and light backgrounds.
2. `authvane-logo-mono-white.svg`: single-colour mark for dark backgrounds, photos and merchandise.
3. `authvane-logo-mono-dark.svg`: single-colour mark in Midnight for light backgrounds, print and documents.
4. `authvane-lockup-on-dark.svg`: horizontal logo (mark and wordmark) for dark backgrounds.
5. `authvane-lockup-on-light.svg`: horizontal logo for light backgrounds.
6. `authvane-avatar.svg`, `authvane-avatar.png` (Portable Network Graphics, 1024 × 1024) and `authvane-avatar-512.png`: square avatar for the GitHub organization, npm organization and social accounts. Platforms crop the corners themselves, so the artwork is full-bleed.
7. `authvane-favicon.svg`, `authvane-favicon-32.png` and `authvane-favicon-192.png`: simplified mark for browser tabs and the docs site.
8. `authvane-social-preview.svg` and `authvane-social-preview.png` (1280 × 640): repository social card shown when a GitHub link is shared.
9. `authvane-profile-banner.svg` and `authvane-profile-banner.png` (2560 × 640, 2x of 1280 × 320): header for the organization profile README and documentation pages.
10. `authvane-brand-sheet.svg` and `authvane-brand-sheet.png`: one-page overview of the identity.

The earlier assets (`authvane-mark.svg`, `authvane-icon.svg`, `authvane-banner.svg`) are kept untouched for reference.

All wordmarks and taglines are converted to outlines, so the files render the same everywhere without depending on installed fonts.

## Colour

The palette is the same as the original assets.

1. Midnight `#050A1A`: primary background.
2. Abyss `#02040B`: deepest background and the core ring fill.
3. Deep Navy `#0D1B38`: shield surface (top), with Navy Shade `#060C1C` at the bottom.
4. Denim `#1E3A8A`, Indigo `#1E40AF`, Royal `#1D4ED8`: deep vane facets and shadows.
5. Cobalt `#2563EB`: primary brand blue. Use it for "vane" in the wordmark on light backgrounds, links and primary buttons.
6. Azure `#3B82F6`, Sky `#60A5FA`: light vane facets, wordmark gradient start on dark backgrounds.
7. Cyan `#38BDF8`: highlight, shield rim gradient start, wordmark gradient end.
8. Mist `#93C5FD`: taglines and secondary text on dark backgrounds.
9. Ice `#DBEAFE` and White `#FFFFFF`: the core dot and "auth" in the wordmark on dark backgrounds.

## Typography

1. Wordmark and headings: Inter Display Bold, tight tracking (about −3.5 % of the font size).
2. Taglines and labels: Inter SemiBold, uppercase, wide tracking (about +16 % of the font size).
3. Body text and UI (User Interface): Inter Regular and Medium.

Inter is free under the SIL Open Font License: https://rsms.me/inter/

## Usage rules

1. Keep clear space around the mark equal to the radius of the core ring at the size it is used, and at least a quarter of the mark's height around the lockup.
2. Use the colour mark at 24 px and above; below that, use `authvane-favicon.svg`, which drops the ring detail.
3. Use the mono marks when only one colour is available. Do not recolour the colour mark.
4. Do not stretch, rotate, outline, add shadows to or change the proportions between the mark and the wordmark.
5. Always write the name in lowercase in the wordmark (`authvane`) and as "Authvane" in running text.

## Applying the set on GitHub

1. Open the organization profile settings at https://github.com/organizations/authvane-dev/settings/profile and upload `authvane-avatar.png` as the profile picture.
2. Open the repository settings at https://github.com/authvane-dev/authvane/settings, find "Social preview", choose "Edit", then "Upload an image" and select `authvane-social-preview.png`.
3. To show a header that switches with the reader's theme in a README, use the lockups like this:

```html
<picture>
  <source media="(prefers-color-scheme: dark)" srcset="docs/assets/authvane-lockup-on-dark.svg">
  <img src="docs/assets/authvane-lockup-on-light.svg" alt="Authvane" height="72">
</picture>
```

4. For the organization profile page, create a public repository named `.github` at https://github.com/organizations/authvane-dev/repositories/new, add `profile/README.md`, and use `authvane-profile-banner.png` as its header image.
