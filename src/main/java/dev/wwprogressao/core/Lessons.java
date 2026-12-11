package dev.wwprogressao.core;

import java.util.*;

/**
 * Aulas em andamento. Ficam so na memoria: se o servidor reiniciar no meio da aula,
 * o professor so inicia de novo. O que importa (quem aprendeu, quem assistiu) vai
 * para o MagicData na hora da aprovacao e do encerramento.
 */
public final class Lessons {
    private Lessons() {}

    public static final class Lesson {
        public final UUID teacher;
        public final String teacherName;
        public final String spellId;
        public final long start = System.currentTimeMillis();
        public final Set<UUID> students = new LinkedHashSet<>();
        public final Set<UUID> approved = new LinkedHashSet<>();
        public String turma = "";

        Lesson(UUID teacher, String teacherName, String spellId) {
            this.teacher = teacher;
            this.teacherName = teacherName;
            this.spellId = spellId;
        }
    }

    private static final Map<UUID, Lesson> ACTIVE = new LinkedHashMap<>();

    public static Lesson of(UUID teacher) { return ACTIVE.get(teacher); }

    public static Lesson start(UUID teacher, String name, String spellId) {
        Lesson l = new Lesson(teacher, name, spellId);
        ACTIVE.put(teacher, l);
        return l;
    }

    public static Lesson end(UUID teacher) { return ACTIVE.remove(teacher); }

    public static Collection<Lesson> all() { return ACTIVE.values(); }

    public static void clear() { ACTIVE.clear(); }
}
