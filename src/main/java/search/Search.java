package search;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;

/**
 * Search the lines of a file for a pattern.
 *
 * <p>Usage:
 *
 * <pre>
 *   search [search] [OPTIONS] &lt;pattern&gt; &lt;file&gt;
 * </pre>
 *
 * <p>The leading {@code search} word may be omitted. Supported options are
 * modeled on Linux grep:
 *
 * <pre>
 *   -i, --ignore-case   ignore case distinctions in the pattern
 *   -w, --word-match    match only whole words
 *   -v, --invert-match  print lines that do not match
 *   -n, --line-number   prefix each printed line with its line number
 *   -c, --count         print only the number of selected lines
 *       --              treat the rest of the line as pattern and file
 * </pre>
 *
 * <p>Short options may be combined, e.g. {@code -in}. Matching is a plain
 * substring test by default, like grep. With no arguments the program reads
 * {@code search ...} commands from standard input ({@code quit} or
 * {@code exit} to stop).
 */
public final class Search {

    private static final int SUCCESS = 0;
    private static final int ERROR = 2;

    private static final String USAGE =
            "Usage: search [search] [OPTIONS] <pattern> <file>\n"
            + "Options:\n"
            + "  -i, --ignore-case   ignore case distinctions in the pattern\n"
            + "  -w, --word-match    match only whole words\n"
            + "  -v, --invert-match  print lines that do not match\n"
            + "  -n, --line-number   prefix each printed line with its line number\n"
            + "  -c, --count         print only the number of selected lines\n"
            + "      --              treat the rest of the line as pattern and file";

    private Search() {
        // Utility class.
    }

    public static void main(String[] args) {
        if (args.length == 0) {
            runShell();
            return;
        }
        int status = execute(args);
        if (status != SUCCESS) {
            System.exit(status);
        }
    }

    /** Runs a single search command and returns the process exit code. */
    private static int execute(String[] args) {
        int index = args.length > 0 && args[0].equals("search") ? 1 : 0;
        Options options = new Options();
        boolean optionsEnded = false;

        while (index < args.length && !optionsEnded) {
            String arg = args[index];
            if (arg.equals("--")) {
                optionsEnded = true;
                index++;
            } else if (arg.equals("--ignore-case")) {
                options.ignoreCase = true;
                index++;
            } else if (arg.equals("--word-match")) {
                options.wholeWord = true;
                index++;
            } else if (arg.equals("--invert-match")) {
                options.invert = true;
                index++;
            } else if (arg.equals("--line-number")) {
                options.lineNumbers = true;
                index++;
            } else if (arg.equals("--count")) {
                options.count = true;
                index++;
            } else if (arg.length() > 1 && arg.charAt(0) == '-') {
                if (arg.charAt(1) == '-') {
                    return usageError("unrecognized option '" + arg + "'");
                }
                for (int i = 1; i < arg.length(); i++) {
                    switch (arg.charAt(i)) {
                        case 'i':
                            options.ignoreCase = true;
                            break;
                        case 'w':
                            options.wholeWord = true;
                            break;
                        case 'v':
                            options.invert = true;
                            break;
                        case 'n':
                            options.lineNumbers = true;
                            break;
                        case 'c':
                            options.count = true;
                            break;
                        default:
                            return usageError(
                                    "invalid option -- '" + arg.charAt(i) + "'");
                    }
                }
                index++;
            } else {
                break;
            }
        }

        if (args.length - index != 2) {
            System.err.println(USAGE);
            return ERROR;
        }
        return search(args[index], args[index + 1], options);
    }

    private static int usageError(String message) {
        System.err.println("search: " + message);
        System.err.println(USAGE);
        return ERROR;
    }

    /**
     * Prints the lines of {@code file} selected by {@code options}.
     *
     * @return {@link #SUCCESS} if the file was read, {@link #ERROR} otherwise
     */
    private static int search(String pattern, String file, Options options) {
        Path path = Paths.get(file);
        if (!Files.exists(path)) {
            System.err.println("search: " + file + ": No such file or directory");
            return ERROR;
        }
        if (Files.isDirectory(path)) {
            System.err.println("search: " + file + ": Is a directory");
            return ERROR;
        }

        long selected = 0;
        int lineNumber = 0;
        try (BufferedReader reader =
                     Files.newBufferedReader(path, StandardCharsets.UTF_8)) {
            String line;
            while ((line = reader.readLine()) != null) {
                lineNumber++;
                boolean match = matches(line, pattern, options);
                if (options.invert) {
                    match = !match;
                }
                if (!match) {
                    continue;
                }
                selected++;
                if (options.count) {
                    continue;
                }
                if (options.lineNumbers) {
                    System.out.print(lineNumber);
                    System.out.print(':');
                }
                System.out.println(line);
            }
        } catch (IOException e) {
            System.err.println("search: " + file + ": " + e.getMessage());
            return ERROR;
        }

        if (options.count) {
            System.out.println(selected);
        }
        return SUCCESS;
    }

    /** Returns whether {@code line} contains a match for {@code pattern}. */
    private static boolean matches(String line, String pattern, Options options) {
        if (pattern.isEmpty()) {
            // An empty pattern matches every line, except in whole-word mode
            // where there is no word to match.
            return !options.wholeWord;
        }

        int last = line.length() - pattern.length();
        for (int i = 0; i <= last; i++) {
            if (!line.regionMatches(options.ignoreCase, i, pattern, 0,
                    pattern.length())) {
                continue;
            }
            if (!options.wholeWord) {
                return true;
            }
            int end = i + pattern.length();
            boolean leftBoundary = i == 0 || !isWordChar(line.charAt(i - 1));
            boolean rightBoundary =
                    end == line.length() || !isWordChar(line.charAt(end));
            if (leftBoundary && rightBoundary) {
                return true;
            }
        }
        return false;
    }

    /** Word characters, as used by whole-word matching: letters, digits, _. */
    private static boolean isWordChar(char c) {
        return Character.isLetterOrDigit(c) || c == '_';
    }

    /** Reads {@code search <pattern> <file>} commands from standard input. */
    private static void runShell() {
        boolean interactive = System.console() != null;
        try (BufferedReader in = new BufferedReader(
                new InputStreamReader(System.in, StandardCharsets.UTF_8))) {
            while (true) {
                if (interactive) {
                    System.out.print("> ");
                    System.out.flush();
                }
                String line = in.readLine();
                if (line == null) {
                    break;
                }
                List<String> tokens = tokenize(line);
                if (tokens.isEmpty()) {
                    continue;
                }
                String command = tokens.get(0);
                if (command.equals("quit") || command.equals("exit")) {
                    break;
                }
                if (!command.equals("search")) {
                    System.err.println(USAGE);
                    continue;
                }
                execute(tokens.toArray(new String[0]));
            }
        } catch (IOException e) {
            System.err.println("search: cannot read command: " + e.getMessage());
        }
    }

    /** Splits a command line on whitespace, keeping "quoted parts" together. */
    private static List<String> tokenize(String line) {
        List<String> tokens = new ArrayList<>();
        StringBuilder current = new StringBuilder();
        boolean quoted = false;
        for (int i = 0; i < line.length(); i++) {
            char c = line.charAt(i);
            if (c == '"') {
                quoted = !quoted;
            } else if (!quoted && Character.isWhitespace(c)) {
                if (current.length() > 0) {
                    tokens.add(current.toString());
                    current.setLength(0);
                }
            } else {
                current.append(c);
            }
        }
        if (current.length() > 0) {
            tokens.add(current.toString());
        }
        return tokens;
    }

    /** Command-line switches. */
    private static final class Options {
        boolean ignoreCase;
        boolean wholeWord;
        boolean invert;
        boolean lineNumbers;
        boolean count;
    }
}
