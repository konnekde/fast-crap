package tech.konnek.fastcrap.modules.reports.internal.html;

import tech.konnek.fastcrap.modules.reports.ReportFiles;
import tech.konnek.fastcrap.modules.reports.internal.ReportFile;
import tech.konnek.fastcrap.modules.scoring.MethodScore;
import tech.konnek.fastcrap.modules.scoring.ScoringResult;
import tech.konnek.fastcrap.modules.scoring.Summary;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import java.util.stream.Collectors;

public final class HtmlReportFile implements ReportFile {

    private static final double PERCENT = 100.0;

    private static final String PAGE = """
            <!DOCTYPE html>
            <html lang="en">
            <head>
            <meta charset="utf-8">
            <title>fast-crap report</title>
            <style>
            body { font-family: sans-serif; margin: 1.5em; }
            h1 { font-size: 1.4em; margin-bottom: 0.2em; }
            table { border-collapse: collapse; }
            th, td { padding: 0.25em 0.75em; text-align: right; }
            th { cursor: pointer; border-bottom: 2px solid #888; user-select: none; }
            th:last-child, td:last-child { text-align: left; }
            th[aria-sort=ascending]::after { content: " \\25B4"; }
            th[aria-sort=descending]::after { content: " \\25BE"; }
            tr.above { background: #fdd; color: #900; }
            </style>
            </head>
            <body>
            <h1>fast-crap report</h1>
            {summary}
            <p><label>Filter: <input id="filter" type="text"></label></p>
            <table>
            <thead>
            <tr><th data-type="number" data-first="descending" aria-sort="descending">CRAP</th>\
            <th data-type="number" data-first="descending">CC</th>\
            <th data-type="number" data-first="ascending">Coverage</th>\
            <th data-type="text" data-first="ascending">Method</th></tr>
            </thead>
            <tbody>
            {rows}
            </tbody>
            </table>
            <p>Click a column header to sort; click again to reverse. Rows above the threshold are red. \
            The filter hides rows whose method does not contain the typed text (case ignored).</p>
            <script>
            (function () {
              var body = document.querySelector('tbody');
              var headers = Array.prototype.slice.call(document.querySelectorAll('th'));
              var filter = document.getElementById('filter');
              function valueOf(row, column, numeric) {
                var text = row.cells[column].textContent;
                return numeric ? parseFloat(text) : text;
              }
              headers.forEach(function (header, column) {
                header.addEventListener('click', function () {
                  var numeric = header.dataset.type === 'number';
                  var current = header.getAttribute('aria-sort');
                  var direction = header.dataset.first;
                  if (current) {
                    direction = current === 'ascending' ? 'descending' : 'ascending';
                  }
                  headers.forEach(function (other) { other.removeAttribute('aria-sort'); });
                  header.setAttribute('aria-sort', direction);
                  var sign = direction === 'ascending' ? 1 : -1;
                  var rows = Array.prototype.slice.call(body.rows);
                  rows.sort(function (a, b) {
                    var left = valueOf(a, column, numeric);
                    var right = valueOf(b, column, numeric);
                    return sign * (left < right ? -1 : left > right ? 1 : 0);
                  });
                  rows.forEach(function (row) { body.appendChild(row); });
                });
              });
              filter.addEventListener('input', function () {
                var needle = filter.value.toLowerCase();
                Array.prototype.forEach.call(body.rows, function (row) {
                  row.hidden = row.cells[3].textContent.toLowerCase().indexOf(needle) < 0;
                });
              });
            }());
            </script>
            </body>
            </html>
            """;

    @Override
    public void save(ScoringResult result, ReportFiles files, Path file) throws IOException {
        Files.writeString(file, page(result));
    }

    private static String page(ScoringResult result) {
        final String rows = result.scores().stream().map(HtmlReportFile::row).collect(Collectors.joining("\n"));
        return PAGE.replace("{summary}", summary(result.summary())).replace("{rows}", rows);
    }

    private static String summary(Summary summary) {
        return String.join("\n",
                String.format(Locale.ROOT, "<p>coverage: %s - threshold %.1f</p>",
                        summary.coverage().name().toLowerCase(Locale.ROOT), summary.threshold()),
                String.format(Locale.ROOT,
                        "<p>%d methods - %d above threshold (%.1f%%) - highest %.1f - CRAP load %.1f</p>",
                        summary.methods(), summary.aboveThreshold(), summary.percentAboveThreshold(),
                        summary.highest(), summary.crapLoad()));
    }

    private static String row(MethodScore score) {
        return String.format(Locale.ROOT, "<tr%s><td>%.1f</td><td>%d</td><td>%.1f%%</td><td>%s</td></tr>",
                score.aboveThreshold() ? " class=\"above\"" : "", score.crap(), score.complexity(),
                score.coverage() * PERCENT, escaped(score.id().displayName()));
    }

    private static String escaped(String text) {
        return text.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
    }
}
