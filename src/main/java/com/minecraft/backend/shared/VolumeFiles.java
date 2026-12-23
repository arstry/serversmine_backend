package com.minecraft.backend.shared;

import com.minecraft.backend.config.messages.ServerConfig;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.channels.Channels;
import java.nio.channels.SeekableByteChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.DirectoryStream;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.FileSystemLoopException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.NoSuchFileException;
import java.nio.file.NotDirectoryException;
import java.nio.file.OpenOption;
import java.nio.file.Path;
import java.nio.file.SecureDirectoryStream;
import java.nio.file.StandardOpenOption;
import java.nio.file.attribute.BasicFileAttributeView;
import java.nio.file.attribute.BasicFileAttributes;
import java.nio.file.attribute.PosixFileAttributeView;
import java.nio.file.attribute.UserPrincipalLookupService;
import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.Set;

/**
 * Files of a server's data volume, reached without ever following a link,
 * even one a plugin or mod makes while the backend works. Checking a path
 * and then opening it leaves a gap a running server can use to swap a folder
 * for a link; here every step goes from the folder already open to the next
 * name in it (openat with O_NOFOLLOW), so there is no path to swap.
 *
 * <p>For what the backend does while the server may run: properties, RCON,
 * players, plugins and mods, backups. A link on the way is refused (403).
 */
public final class VolumeFiles {

    /** A text file the server keeps (properties, JSON lists) is far smaller. */
    static final long MAX_TEXT = 16L * 1024 * 1024;

    private static final LinkOption[] NO_LINKS = {LinkOption.NOFOLLOW_LINKS};
    private static final SecureRandom RANDOM = new SecureRandom();

    private VolumeFiles() {
    }

    /** The volume's top folder: a mount point, which the server cannot swap. */
    public static Dir root(Path dataDir) {
        try {
            if (Files.newDirectoryStream(dataDir) instanceof SecureDirectoryStream<Path> stream) {
                return new Dir(stream, dataDir, "");
            }
        } catch (IOException e) {
            throw ApiException.failed("Cannot open " + dataDir + ": " + e.getMessage());
        }
        throw ApiException.failed("This system cannot open " + dataDir + " safely (no openat)");
    }

    /**
     * A folder of the volume by its relative path ("" for the top), or null
     * when some part of it, the volume's folder included, is missing.
     */
    public static Dir open(Path dataDir, String relative) {
        if (!Files.isDirectory(dataDir)) {
            return null;
        }
        Dir dir = root(dataDir);
        for (String name : names(relative)) {
            Dir current = dir;
            try (current) {
                dir = current.dir(name);
            }
            if (dir == null) {
                return null;
            }
        }
        return dir;
    }

    /** "a/b/c" → its names; nothing that could leave the folder. */
    static List<String> names(String relative) {
        List<String> names = new ArrayList<>();
        for (String name : relative.split("/")) {
            if (name.isEmpty() || name.equals(".")) {
                continue;
            }
            check(name);
            names.add(name);
        }
        return names;
    }

    private static void check(String name) {
        if (name.equals("..") || name.contains("/") || name.contains("\\") || name.contains("\0")) {
            throw ApiException.badRequest("Invalid name in the data volume: " + name);
        }
    }

    /** One open folder of the volume; every name given to it is a plain name inside it. */
    public static final class Dir implements AutoCloseable {

        private final SecureDirectoryStream<Path> stream;
        private final Path path;
        private final String relative;

        private Dir(SecureDirectoryStream<Path> stream, Path path, String relative) {
            this.stream = stream;
            this.path = path;
            this.relative = relative;
        }

        /** Its path, for messages and for files created where no other way exists. */
        public Path path() {
            return path;
        }

        /** A folder in it, or null when missing; refused when it is a link or a file. */
        public Dir dir(String name) {
            check(name);
            try {
                return new Dir((SecureDirectoryStream<Path>) stream.newDirectoryStream(Path.of(name), NO_LINKS),
                        path.resolve(name), shown(name));
            } catch (NoSuchFileException e) {
                return null;
            } catch (FileSystemLoopException e) {
                throw link(name);
            } catch (NotDirectoryException e) {
                throw ApiException.conflict(shown(name) + " is a file, not a folder");
            } catch (IOException e) {
                throw ApiException.failed("Cannot open " + path.resolve(name) + ": " + e.getMessage());
            }
        }

        /** The folder in it, made first when missing (only ever an empty folder). */
        public Dir dirOrCreate(String name) {
            Dir dir = dir(name);
            if (dir != null) {
                return dir;
            }
            try {
                // mkdir never follows a link: one already there makes it fail
                Files.createDirectory(path.resolve(name));
            } catch (FileAlreadyExistsException e) {
                // Made meanwhile; opened below, link or not
            } catch (IOException e) {
                throw ApiException.failed("Cannot create " + path.resolve(name) + ": " + e.getMessage());
            }
            dir = dir(name);
            if (dir == null) {
                throw ApiException.failed("Cannot create " + path.resolve(name));
            }
            return dir;
        }

        /** What the entry is, without following it; null when missing. */
        public BasicFileAttributes attributes(String name) {
            check(name);
            try {
                return stream.getFileAttributeView(Path.of(name), BasicFileAttributeView.class, NO_LINKS)
                        .readAttributes();
            } catch (NoSuchFileException e) {
                return null;
            } catch (IOException e) {
                throw ApiException.failed("Cannot read " + path.resolve(name) + ": " + e.getMessage());
            }
        }

        /** The names in it, of any kind. */
        public List<String> list() {
            List<String> names = new ArrayList<>();
            try (DirectoryStream<Path> again = stream.newDirectoryStream(Path.of("."), NO_LINKS)) {
                again.forEach(entry -> names.add(entry.getFileName().toString()));
            } catch (IOException e) {
                throw ApiException.failed("Cannot list " + path + ": " + e.getMessage());
            }
            return names;
        }

        /** A regular file's content to read, never through a link; null when missing. */
        public InputStream read(String name) {
            BasicFileAttributes attributes = attributes(name);
            if (attributes == null) {
                return null;
            }
            if (attributes.isSymbolicLink()) {
                throw link(name);
            }
            if (!attributes.isRegularFile()) {
                throw ApiException.conflict(shown(name) + " is not a file");
            }
            return Channels.newInputStream(channel(name, StandardOpenOption.READ));
        }

        /** A text file whole, or null when missing. */
        public String readText(String name) {
            try (InputStream in = read(name)) {
                if (in == null) {
                    return null;
                }
                byte[] bytes = in.readNBytes((int) MAX_TEXT + 1);
                if (bytes.length > MAX_TEXT) {
                    throw ApiException.failed(shown(name) + " is too large to read");
                }
                return new String(bytes, StandardCharsets.UTF_8);
            } catch (IOException e) {
                throw ApiException.failed("Cannot read " + path.resolve(name) + ": " + e.getMessage());
            }
        }

        /** Its lines; none when the file is missing. */
        public List<String> lines(String name) {
            String text = readText(name);
            return text == null ? List.of() : text.lines().toList();
        }

        /**
         * Writes the file through a temporary one beside it, owned by the
         * server's user, then puts it in place: whatever had that name, a link
         * included, is replaced, never followed.
         */
        public void write(String name, InputStream content, ServerConfig owner) {
            check(name);
            Path temp = Path.of("." + name + "." + HexFormat.of().formatHex(bytes(6)) + ".tmp");
            try (content) {
                try (OutputStream out = Channels.newOutputStream(channel(temp.toString(),
                        StandardOpenOption.CREATE_NEW, StandardOpenOption.WRITE))) {
                    content.transferTo(out);
                }
                adopt(temp.toString(), owner);
                stream.move(temp, stream, Path.of(name));
            } catch (IOException e) {
                throw ApiException.failed("Cannot write " + path.resolve(name) + ": " + e.getMessage());
            } finally {
                try {
                    stream.deleteFile(temp);
                } catch (IOException ignored) {
                    // Already moved into place
                }
            }
        }

        public void write(String name, String content, ServerConfig owner) {
            write(name, new java.io.ByteArrayInputStream(content.getBytes(StandardCharsets.UTF_8)), owner);
        }

        /** Removes a file (or a link itself); false when it is missing. */
        public boolean delete(String name) {
            check(name);
            try {
                stream.deleteFile(Path.of(name));
                return true;
            } catch (NoSuchFileException e) {
                return false;
            } catch (IOException e) {
                throw ApiException.failed("Cannot delete " + path.resolve(name) + ": " + e.getMessage());
            }
        }

        /** Gives the entry to the server's PUID/PGID, without following it. */
        public void adopt(String name, ServerConfig config) {
            Integer uid = DataFiles.number(config.env().get("PUID"));
            Integer gid = DataFiles.number(config.env().get("PGID"));
            if (uid == null && gid == null) {
                return;
            }
            try {
                UserPrincipalLookupService lookup = path.getFileSystem().getUserPrincipalLookupService();
                PosixFileAttributeView view = stream.getFileAttributeView(Path.of(name),
                        PosixFileAttributeView.class, NO_LINKS);
                if (uid != null) {
                    view.setOwner(lookup.lookupPrincipalByName(uid.toString()));
                }
                if (gid != null) {
                    view.setGroup(lookup.lookupPrincipalByGroupName(gid.toString()));
                }
            } catch (IOException | UnsupportedOperationException | SecurityException e) {
                // Not root (tests, development): the files keep the backend's owner
            }
        }

        @Override
        public void close() {
            try {
                stream.close();
            } catch (IOException ignored) {
                // Nothing left to release
            }
        }

        private SeekableByteChannel channel(String name, OpenOption... options) {
            Set<OpenOption> all = new java.util.HashSet<>(List.of(options));
            all.add(LinkOption.NOFOLLOW_LINKS);
            try {
                return stream.newByteChannel(Path.of(name), all);
            } catch (FileSystemLoopException e) {
                throw link(name);
            } catch (IOException e) {
                // A link swapped in after the check: O_NOFOLLOW refuses it (ELOOP)
                if (e.getMessage() != null && e.getMessage().contains("symbolic links")) {
                    throw link(name);
                }
                throw ApiException.failed("Cannot open " + path.resolve(name) + ": " + e.getMessage());
            }
        }

        private String shown(String name) {
            return relative.isEmpty() ? name : relative + "/" + name;
        }

        private ApiException link(String name) {
            return ApiException.forbidden(shown(name) + " is a link: the backend never follows links in the data volume");
        }
    }

    private static byte[] bytes(int count) {
        byte[] bytes = new byte[count];
        RANDOM.nextBytes(bytes);
        return bytes;
    }
}
