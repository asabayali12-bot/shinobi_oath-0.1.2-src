package dev.shinobioath.quest;

import java.util.List;

/** Задание целиком: шаги и награда. */
public record Plan(String title, String about, List<Step> steps, int jp, int xp) {}
