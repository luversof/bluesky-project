package net.luversof.api.poe.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class ExtractResumeTest {

  @TempDir Path tmp;

  private ExtractResume resume(Path file) {
    return new ExtractResume(file, Duration.ofMillis(50), Duration.ofMillis(300));
  }

  private static void age(Path file, Duration by) throws Exception {
    Files.setLastModifiedTime(file, FileTime.from(Instant.now().minus(by)));
  }

  @Test
  void 끝까지_돌면_표시가_남지_않는다() {
    Path file = tmp.resolve("work/extract-running");
    ExtractResume resume = resume(file);
    resume.begin(1, "toLatest=true");
    assertThat(resume.pending()).contains(new ExtractResume.Pending(1, "toLatest=true"));
    resume.finish();
    assertThat(file).doesNotExist();
    assertThat(resume.pending()).isEmpty();
  }

  @Test
  void 도는_동안에는_갱신_시각을_새로_써서_끊긴_것으로_보이지_않는다() throws Exception {
    Path file = tmp.resolve("extract-running");
    ExtractResume resume = resume(file);
    resume.begin(1, "");
    age(file, Duration.ofSeconds(10));
    assertThat(resume.isStale()).isTrue();
    Thread.sleep(200);
    assertThat(resume.isStale()).isFalse();
    resume.finish();
  }

  @Test
  void 종료_중에_끝나면_표시를_남겨_다음_기동이_이어서_한다() {
    Path file = tmp.resolve("extract-running");
    ExtractResume resume = resume(file);
    resume.begin(2, "x");
    resume.interrupted();
    resume.finish();
    assertThat(resume.pending()).contains(new ExtractResume.Pending(2, "x"));
  }

  @Test
  void 끊긴_실행은_다음_횟수로_다시_시작한다() throws Exception {
    Path file = tmp.resolve("extract-running");
    Files.writeString(file, "attempt=1\nargs=toLatest=true\n");
    age(file, Duration.ofSeconds(10));
    List<String> started = new ArrayList<>();
    Thread thread =
        resume(file).resumeWhenStale(3, (attempt, args) -> started.add(attempt + " " + args));
    thread.join(2000);
    assertThat(started).containsExactly("2 toLatest=true");
  }

  @Test
  void 이전_실행이_아직_살아_있으면_끝날_때까지_기다린다() throws Exception {
    Path file = tmp.resolve("extract-running");
    ExtractResume other = resume(file);
    other.begin(1, "");
    List<Integer> started = new ArrayList<>();
    Thread thread = resume(file).resumeWhenStale(3, (attempt, args) -> started.add(attempt));
    Thread.sleep(500);
    assertThat(started).isEmpty();
    // 이전 실행이 정상으로 끝나면 이어서 할 것이 없다
    other.finish();
    thread.join(2000);
    assertThat(thread.isAlive()).isFalse();
    assertThat(started).isEmpty();
  }

  @Test
  void 두_곳이_동시에_이어서_하려_하면_한_곳만_실행한다() throws Exception {
    Path file = tmp.resolve("extract-running");
    Files.writeString(file, "attempt=1\nargs=\n");
    age(file, Duration.ofSeconds(10));
    List<Integer> started = java.util.Collections.synchronizedList(new ArrayList<>());
    List<Thread> threads = new ArrayList<>();
    for (int i = 0; i < 8; i++) {
      threads.add(resume(file).resumeWhenStale(3, (attempt, args) -> started.add(attempt)));
    }
    for (Thread thread : threads) {
      thread.join(2000);
    }
    assertThat(started).containsExactly(2);
  }

  @Test
  void 정해진_횟수를_넘으면_포기하고_표시를_지운다() throws Exception {
    Path file = tmp.resolve("extract-running");
    Files.writeString(file, "attempt=3\nargs=\n");
    age(file, Duration.ofSeconds(10));
    List<Integer> started = new ArrayList<>();
    Thread thread = resume(file).resumeWhenStale(3, (attempt, args) -> started.add(attempt));
    thread.join(2000);
    assertThat(started).isEmpty();
    assertThat(file).doesNotExist();
  }

  @Test
  void 표시가_없으면_아무것도_하지_않는다() throws Exception {
    List<Integer> started = new ArrayList<>();
    Thread thread =
        resume(tmp.resolve("extract-running"))
            .resumeWhenStale(3, (attempt, args) -> started.add(attempt));
    thread.join(2000);
    assertThat(started).isEmpty();
  }
}
