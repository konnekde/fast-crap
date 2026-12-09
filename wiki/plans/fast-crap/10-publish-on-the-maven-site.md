# Slice 10 -- Publish the scores on the project's Maven site

Part of [fast-crap](../fast-crap.md).

A team that publishes a Maven site (for its own developers, or for users of a library) gets a
"fast-crap" page beside its other project reports, so anyone reading the site sees the CRAP scores
of the published build without running anything.

## The change

- `ReportMojo` from slice 9 listed under `<reporting>` is called by `maven-site-plugin`; with
  `isExternalReport()` true and output name `fast-crap/index`, the site's "Project Reports" page
  links to `fast-crap/index.html`, which `executeReport` writes into the site directory.
- `maven-reporting-impl` 4.0.0 renders with Doxia 2, which older `maven-site-plugin` releases
  cannot drive (Maven 3.9's default binding is older). First step of the slice: find the lowest
  `maven-site-plugin` release that supports Doxia 2 from its release notes, and pin that version
  in the invoker project and the README snippet. If no released version supports it, stop and raise
  it with the maintainer before writing code.
- Site generation compiles nothing and runs no tests on its own, so the documented command is
  `mvn verify site`.
- README: a "Maven site" section with the `<reporting>` snippet (the `fast-crap-maven-plugin`
  with `<threshold>` and a `reportSet` naming `report`) and the pinned site plugin.

## The tests that prove it

- Invoker project `report-site` -- `mvn verify site` with the goal under `<reporting>` and the
  pinned `maven-site-plugin` -> `target/site/fast-crap/index.html` exists and lists the failing
  method; `target/site/project-reports.html` links to `fast-crap/index.html`; `BUILD SUCCESS`.

## How a human sees it working

```text
mvn -B install
cd fast-crap-maven-plugin/src/it/report-site
mvn verify site
xdg-open target/site/project-reports.html
```

The site shows "fast-crap" under Project Reports; clicking it opens the sortable page with the
method above the threshold in red. Whoever reads the published site now sees the scores.

## Depends on

Slice 9: this slice reuses its `report` goal unchanged and adds only the site wiring, its version
pin and the documentation.
