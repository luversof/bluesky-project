package net.luversof.api.poe.service;

import java.io.IOException;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.StandardCopyOption;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.HashSet;
import java.util.Set;
import java.util.concurrent.TimeUnit;

/**
 * PoB 소스 복사본 맞추기. k8s pod 은 느린 호스트 폴더 대신 기동 때 복사한 로컬 폴더에서 엔진을 돌린다. 데이터 갱신은 호스트 폴더의 PoB 만 새로 받으므로,
 * 갱신 뒤 복사본을 맞추지 않으면 새 게임 데이터를 옛 엔진(옛 패시브 트리)으로 계산해 결과가 비어 버린다.
 */
public final class PobSourceMirror {

  private PobSourceMirror() {}

  /**
   * from 을 to 에 똑같이 맞춘다(.git 제외) — 크기나 수정 시각(초)이 다른 파일만 복사하고 from 에 없는 파일은 지운다.
   *
   * @return 바뀐 파일 수. 둘이 같은 폴더거나(로컬 개발) from 에 소스가 없으면 0
   */
  public static int sync(Path from, Path to) throws IOException {
    Path source = from.toAbsolutePath().normalize();
    Path target = to.toAbsolutePath().normalize();
    if (source.equals(target) || !Files.isDirectory(source.resolve("src"))) {
      return 0;
    }
    int[] changed = {0};
    Set<Path> kept = new HashSet<>();
    Files.walkFileTree(
        source,
        new SimpleFileVisitor<>() {
          @Override
          public FileVisitResult preVisitDirectory(Path dir, BasicFileAttributes attrs)
              throws IOException {
            if (isGit(dir)) {
              return FileVisitResult.SKIP_SUBTREE;
            }
            Files.createDirectories(target.resolve(source.relativize(dir)));
            return FileVisitResult.CONTINUE;
          }

          @Override
          public FileVisitResult visitFile(Path file, BasicFileAttributes attrs)
              throws IOException {
            Path relative = source.relativize(file);
            kept.add(relative);
            Path copy = target.resolve(relative);
            if (!same(attrs, copy)) {
              Files.copy(
                  file,
                  copy,
                  StandardCopyOption.REPLACE_EXISTING,
                  StandardCopyOption.COPY_ATTRIBUTES);
              changed[0]++;
            }
            return FileVisitResult.CONTINUE;
          }
        });
    Files.walkFileTree(
        target,
        new SimpleFileVisitor<>() {
          @Override
          public FileVisitResult preVisitDirectory(Path dir, BasicFileAttributes attrs) {
            return isGit(dir) ? FileVisitResult.SKIP_SUBTREE : FileVisitResult.CONTINUE;
          }

          @Override
          public FileVisitResult visitFile(Path file, BasicFileAttributes attrs)
              throws IOException {
            if (!kept.contains(target.relativize(file))) {
              Files.delete(file);
              changed[0]++;
            }
            return FileVisitResult.CONTINUE;
          }
        });
    return changed[0];
  }

  private static boolean isGit(Path dir) {
    return dir.getFileName() != null && ".git".equals(dir.getFileName().toString());
  }

  private static boolean same(BasicFileAttributes source, Path copy) throws IOException {
    if (!Files.isRegularFile(copy, LinkOption.NOFOLLOW_LINKS)) {
      return false;
    }
    BasicFileAttributes target = Files.readAttributes(copy, BasicFileAttributes.class);
    return source.size() == target.size()
        && source.lastModifiedTime().to(TimeUnit.SECONDS)
            == target.lastModifiedTime().to(TimeUnit.SECONDS);
  }
}
