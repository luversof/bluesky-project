package net.luversof.api.poe.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class PobSourceMirrorTest {

  @TempDir Path tmp;

  private static void write(Path file, String text) throws IOException {
    Files.createDirectories(file.getParent());
    Files.writeString(file, text);
  }

  @Test
  void 바뀐_파일만_옮기고_없어진_파일은_지운다() throws IOException {
    Path from = tmp.resolve("host");
    Path to = tmp.resolve("local");
    write(from.resolve("src/TreeData/0_5/tree.lua"), "old");
    write(from.resolve("src/Gone.lua"), "gone");
    write(from.resolve(".git/HEAD"), "ref");
    assertThat(PobSourceMirror.sync(from, to)).isEqualTo(2);
    assertThat(PobSourceMirror.sync(from, to)).isZero();

    write(from.resolve("src/TreeData/1_0/tree.lua"), "new");
    Files.delete(from.resolve("src/Gone.lua"));
    assertThat(PobSourceMirror.sync(from, to)).isEqualTo(2);
    assertThat(to.resolve("src/TreeData/1_0/tree.lua")).hasContent("new");
    assertThat(to.resolve("src/Gone.lua")).doesNotExist();
    assertThat(to.resolve(".git")).doesNotExist();
  }

  @Test
  void 같은_폴더거나_원본이_비면_건드리지_않는다() throws IOException {
    Path to = tmp.resolve("local");
    write(to.resolve("src/A.lua"), "a");
    assertThat(PobSourceMirror.sync(to, to)).isZero();
    assertThat(PobSourceMirror.sync(tmp.resolve("missing"), to)).isZero();
    assertThat(to.resolve("src/A.lua")).exists();
  }
}
