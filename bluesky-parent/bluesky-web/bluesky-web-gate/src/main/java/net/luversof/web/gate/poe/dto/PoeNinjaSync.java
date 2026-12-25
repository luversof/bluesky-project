package net.luversof.web.gate.poe.dto;

/** poe.ninja 동기 상태 중 화면이 쓰는 것 — error 가 있으면 새 스냅샷을 받지 못하고 있다. 두 게임 공용. */
public record PoeNinjaSync(String error) {}
