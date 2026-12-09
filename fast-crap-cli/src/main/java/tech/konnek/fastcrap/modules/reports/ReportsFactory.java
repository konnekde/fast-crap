package tech.konnek.fastcrap.modules.reports;

import tech.konnek.fastcrap.modules.reports.internal.ConsoleSummary;
import tech.konnek.fastcrap.modules.reports.internal.FileReports;
import tech.konnek.fastcrap.modules.reports.internal.html.HtmlReportFile;
import tech.konnek.fastcrap.modules.reports.internal.json.JsonReportFile;
import tech.konnek.fastcrap.modules.reports.internal.xml.Crap4jXmlReportFile;

import java.time.Clock;

public final class ReportsFactory {

    private ReportsFactory() {
    }

    public static Reports reports(String version, Clock clock) {
        return new FileReports(new ConsoleSummary(version), new HtmlReportFile(), new JsonReportFile(version),
                new Crap4jXmlReportFile(clock));
    }
}
