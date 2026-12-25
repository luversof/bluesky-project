package net.luversof.web.gate.poe.dto;

/** 영문 이름과 한글 이름(없으면 null) — 두 게임 공용. */
public record Named(String name, String nameKo) {}
