package com.makethefuture.customautofit;

import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.fs.starfarer.api.characters.MutableCharacterStatsAPI;
import com.fs.starfarer.api.characters.MutableCharacterStatsAPI.SkillLevelAPI;
import com.fs.starfarer.api.characters.PersonAPI;

/**
 * Inspects a ship's assigned officer (or player captain) combat skills and recommends the best-matching FitPreset(s).
 * Used to render subtle gold star (★) markers + hover tooltips on recommended preset buttons and a 1-line preview note.
 */
public final class OfficerSkillAdvisor {

    public static final class Recommendation {
        public final String officerName;
        public final FitPreset primaryPreset;
        public final FitPreset secondaryPreset;
        public final List<String> matchedSkills;
        public final String shortReason;

        public Recommendation(String officerName,
                              FitPreset primaryPreset,
                              FitPreset secondaryPreset,
                              List<String> matchedSkills,
                              String shortReason) {
            this.officerName = officerName;
            this.primaryPreset = primaryPreset;
            this.secondaryPreset = secondaryPreset;
            this.matchedSkills = Collections.unmodifiableList(new ArrayList<String>(matchedSkills));
            this.shortReason = shortReason;
        }

        public boolean isRecommended(FitPreset preset) {
            if (preset == null) return false;
            return preset == primaryPreset || preset == secondaryPreset;
        }

        public String formatTooltipNote() {
            StringBuilder sb = new StringBuilder();
            sb.append("Recommended for ").append(officerName);
            if (!matchedSkills.isEmpty()) {
                sb.append(" (");
                for (int i = 0; i < matchedSkills.size(); i++) {
                    if (i > 0) sb.append(", ");
                    sb.append(matchedSkills.get(i));
                }
                sb.append(")");
            }
            return sb.toString();
        }

        public String formatPreviewLine() {
            StringBuilder sb = new StringBuilder();
            sb.append("Pilot *: ").append(officerName);
            if (!matchedSkills.isEmpty()) {
                sb.append(" (");
                int max = Math.min(3, matchedSkills.size());
                for (int i = 0; i < max; i++) {
                    if (i > 0) sb.append(", ");
                    sb.append(matchedSkills.get(i));
                }
                sb.append(")");
            }
            sb.append(" -> ").append(primaryPreset.getDisplayName());
            if (secondaryPreset != null) {
                sb.append(" / ").append(secondaryPreset.getDisplayName());
            }
            return sb.toString();
        }
    }

    private static final Map<String, String> SKILL_DISPLAY_NAMES = new LinkedHashMap<String, String>();
    static {
        SKILL_DISPLAY_NAMES.put("missile_specialization", "Missile Specialization");
        SKILL_DISPLAY_NAMES.put("point_defense", "Point Defense");
        SKILL_DISPLAY_NAMES.put("gunnery_implants", "Gunnery Implants");
        SKILL_DISPLAY_NAMES.put("energy_weapon_mastery", "Energy Weapon Mastery");
        SKILL_DISPLAY_NAMES.put("ballistic_mastery", "Ballistic Mastery");
        SKILL_DISPLAY_NAMES.put("impact_mitigation", "Impact Mitigation");
        SKILL_DISPLAY_NAMES.put("polarized_armor", "Polarized Armor");
        SKILL_DISPLAY_NAMES.put("helmsmanship", "Helmsmanship");
        SKILL_DISPLAY_NAMES.put("target_analysis", "Target Analysis");
        SKILL_DISPLAY_NAMES.put("ordnance_expert", "Ordnance Expertise");
        SKILL_DISPLAY_NAMES.put("field_modulation", "Field Modulation");
        SKILL_DISPLAY_NAMES.put("combat_endurance", "Combat Endurance");
        SKILL_DISPLAY_NAMES.put("systems_expertise", "Systems Expertise");
        SKILL_DISPLAY_NAMES.put("damage_control", "Damage Control");
    }

    private OfficerSkillAdvisor() {
    }

    /** Extracts combat skills from a Starsector PersonAPI and produces a Recommendation, or null if no relevant combat skills. */
    public static Recommendation analyze(PersonAPI captain) {
        if (captain == null) return null;
        if (captain.isDefault() && !captain.isPlayer()) return null;

        MutableCharacterStatsAPI stats = captain.getStats();
        if (stats == null) return null;

        Map<String, Integer> skills = new LinkedHashMap<String, Integer>();
        try {
            List<SkillLevelAPI> list = stats.getSkillsCopy();
            if (list != null) {
                for (SkillLevelAPI sl : list) {
                    if (sl == null || sl.getSkill() == null) continue;
                    int lvl = Math.round(sl.getLevel());
                    if (lvl > 0) {
                        String id = sl.getSkill().getId();
                        if (id != null) {
                            skills.put(id, Integer.valueOf(lvl));
                        }
                    }
                }
            }
        } catch (Throwable t) {
            for (String id : SKILL_DISPLAY_NAMES.keySet()) {
                int lvl = Math.round(stats.getSkillLevel(id));
                if (lvl > 0) {
                    skills.put(id, Integer.valueOf(lvl));
                }
            }
        }

        if (skills.isEmpty()) return null;
        String name = captain.getNameString();
        if (name == null || name.trim().isEmpty()) {
            name = captain.isPlayer() ? "Player" : "Officer";
        }
        return analyzeSkills(name, skills);
    }

    /** Pure, testable skill-to-preset recommendation engine. */
    public static Recommendation analyzeSkills(String officerName, Map<String, Integer> skillLevels) {
        if (skillLevels == null || skillLevels.isEmpty()) return null;

        Map<FitPreset, Integer> scores = new EnumMap<FitPreset, Integer>(FitPreset.class);
        for (FitPreset p : FitPreset.values()) {
            if (p != FitPreset.SCRAPPER) {
                scores.put(p, Integer.valueOf(0));
            }
        }

        List<String> matched = new ArrayList<String>();
        for (Map.Entry<String, Integer> e : skillLevels.entrySet()) {
            String id = e.getKey();
            int lvl = e.getValue() != null ? e.getValue().intValue() : 0;
            if (id == null || lvl <= 0) continue;
            // Elite skills (level 2) give a modest +1 weight bump over base (level 1)
            int mult = lvl >= 2 ? 2 : 1;
            boolean used = true;

            if ("missile_specialization".equals(id)) {
                add(scores, FitPreset.MISSILE_BOAT, 5 * mult);
                add(scores, FitPreset.BURST, 2 * mult);
            } else if ("point_defense".equals(id)) {
                add(scores, FitPreset.PD_ESCORT, 6 * mult);
                add(scores, FitPreset.SUSTAIN, 1 * mult);
            } else if ("gunnery_implants".equals(id)) {
                add(scores, FitPreset.SNIPER, 4 * mult);
                add(scores, FitPreset.BALANCED, 2 * mult);
                add(scores, FitPreset.SUSTAIN, 1 * mult);
            } else if ("energy_weapon_mastery".equals(id)) {
                add(scores, FitPreset.BURST, 3 * mult);
                add(scores, FitPreset.SNIPER, 3 * mult);
                add(scores, FitPreset.BRAWLER, 2 * mult);
            } else if ("ballistic_mastery".equals(id)) {
                add(scores, FitPreset.BRAWLER, 3 * mult);
                add(scores, FitPreset.SUSTAIN, 2 * mult);
                add(scores, FitPreset.BALANCED, 2 * mult);
            } else if ("impact_mitigation".equals(id)) {
                add(scores, FitPreset.BRAWLER, 4 * mult);
                add(scores, FitPreset.SUSTAIN, 2 * mult);
            } else if ("polarized_armor".equals(id)) {
                add(scores, FitPreset.BRAWLER, 4 * mult);
                add(scores, FitPreset.SUSTAIN, 2 * mult);
            } else if ("helmsmanship".equals(id)) {
                add(scores, FitPreset.BRAWLER, 2 * mult);
                add(scores, FitPreset.SNIPER, 2 * mult);
                add(scores, FitPreset.GLASS_CANNON, 1 * mult);
            } else if ("target_analysis".equals(id)) {
                add(scores, FitPreset.BURST, 3 * mult);
                add(scores, FitPreset.SNIPER, 2 * mult);
                add(scores, FitPreset.MISSILE_BOAT, 2 * mult);
                add(scores, FitPreset.GLASS_CANNON, 2 * mult);
            } else if ("ordnance_expert".equals(id)) {
                add(scores, FitPreset.SUSTAIN, 2 * mult);
                add(scores, FitPreset.BALANCED, 2 * mult);
                add(scores, FitPreset.PD_ESCORT, 1 * mult);
            } else if ("field_modulation".equals(id)) {
                add(scores, FitPreset.SUSTAIN, 3 * mult);
                add(scores, FitPreset.BALANCED, 2 * mult);
            } else if ("combat_endurance".equals(id)) {
                add(scores, FitPreset.SUSTAIN, 3 * mult);
                add(scores, FitPreset.BRAWLER, 2 * mult);
            } else if ("systems_expertise".equals(id)) {
                add(scores, FitPreset.BURST, 2 * mult);
                add(scores, FitPreset.SNIPER, 2 * mult);
                add(scores, FitPreset.GLASS_CANNON, 2 * mult);
            } else if ("damage_control".equals(id)) {
                add(scores, FitPreset.BRAWLER, 3 * mult);
                add(scores, FitPreset.SUSTAIN, 2 * mult);
            } else {
                used = false;
            }

            if (used) {
                String pretty = SKILL_DISPLAY_NAMES.containsKey(id) ? SKILL_DISPLAY_NAMES.get(id) : id;
                if (!matched.contains(pretty)) {
                    matched.add(pretty);
                }
            }
        }

        if (matched.isEmpty()) return null;

        FitPreset best = null;
        int bestScore = 0;
        FitPreset second = null;
        int secondScore = 0;

        for (Map.Entry<FitPreset, Integer> e : scores.entrySet()) {
            int s = e.getValue().intValue();
            if (s > bestScore) {
                second = best;
                secondScore = bestScore;
                best = e.getKey();
                bestScore = s;
            } else if (s > secondScore) {
                second = e.getKey();
                secondScore = s;
            }
        }

        if (best == null || bestScore <= 0) return null;

        // Only surface a secondary recommendation when it is genuinely close (>= 70% of primary score)
        FitPreset effSecond = (second != null && secondScore >= Math.ceil(bestScore * 0.70f)) ? second : null;
        String safeName = (officerName != null && !officerName.trim().isEmpty()) ? officerName.trim() : "Officer";
        String reason = safeName + ": " + joinSkills(matched);
        return new Recommendation(safeName, best, effSecond, matched, reason);
    }

    private static void add(Map<FitPreset, Integer> scores, FitPreset preset, int delta) {
        Integer cur = scores.get(preset);
        scores.put(preset, Integer.valueOf((cur != null ? cur.intValue() : 0) + delta));
    }

    private static String joinSkills(List<String> skills) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < skills.size(); i++) {
            if (i > 0) sb.append(" + ");
            sb.append(skills.get(i));
        }
        return sb.toString();
    }
}
