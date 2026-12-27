import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.Map;
import java.util.TreeMap;
import javax.xml.parsers.DocumentBuilderFactory;
import org.w3c.dom.Element;

// Run with Java 21 after the Maven Checkstyle report. No build dependencies.
class CheckStyleBudget {
    public static void main(String[] args) throws Exception {
        var base = Path.of("").toAbsolutePath().normalize();
        var expected = new HashSet<Path>();
        for (String root : new String[] {"src/main/java", "src/test/java"}) {
            try (var files = Files.walk(base.resolve(root))) {
                files.filter(p -> p.toString().endsWith(".java")).forEach(expected::add);
            }
        }
        if (expected.isEmpty()) throw new IllegalStateException("No Java sources found");

        var factory = DocumentBuilderFactory.newInstance();
        factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
        var report = factory.newDocumentBuilder().parse("target/checkstyle-result.xml");
        var files = report.getElementsByTagName("file");
        var counts = new TreeMap<String, Integer>();
        for (int i = 0; i < files.getLength(); i++) {
            var file = (Element) files.item(i);
            var source = Path.of(file.getAttribute("name")).toAbsolutePath().normalize();
            expected.remove(source);
            var path = base.relativize(source).toString().replace('\\', '/');
            var findings = file.getElementsByTagName("error");
            for (int n = 0; n < findings.getLength(); n++) {
                var issue = (Element) findings.item(n);
                if (!"warning".equals(issue.getAttribute("severity"))) {
                    throw new IllegalStateException(path + " " + issue.getAttribute("message"));
                }
                String rule = issue.getAttribute("source");
                counts.merge(path + " " + rule.substring(rule.lastIndexOf('.') + 1), 1, Integer::sum);
            }
        }
        if (!expected.isEmpty()) throw new IllegalStateException("Unchecked Java sources " + expected);

        var limits = new TreeMap<String, Integer>();
        for (String line : Files.readAllLines(Path.of("scripts/checkstyle-baseline.txt"))) {
            if (line.isBlank() || line.startsWith("#")) continue;
            var split = line.lastIndexOf(' ');
            limits.put(line.substring(0, split), Integer.valueOf(line.substring(split + 1)));
        }
        int regressions = 0;
        for (Map.Entry<String, Integer> entry : counts.entrySet()) {
            int limit = limits.getOrDefault(entry.getKey(), 0);
            if (entry.getValue() > limit) {
                System.err.printf("%s increased from %d to %d%n", entry.getKey(), limit, entry.getValue());
                regressions++;
            }
        }
        int total = counts.values().stream().mapToInt(Integer::intValue).sum();
        System.out.printf("Checkstyle reported %,d warnings and %d file/rule regressions%n", total, regressions);
        if (regressions > 0) System.exit(1);
    }
}
