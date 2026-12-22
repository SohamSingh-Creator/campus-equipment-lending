package edu.sst.campusequipmentlending.service;

import edu.sst.campusequipmentlending.exception.BadRequestException;

import java.util.LinkedHashSet;
import java.util.Locale;
import java.util.Set;

final class TagNormalizer {

    private static final int MAX_TAG_LENGTH = 80;

    private TagNormalizer() {
    }

    static Set<String> normalizeTags(Set<String> rawTags) {
        Set<String> normalized = new LinkedHashSet<>();
        if (rawTags == null) {
            return normalized;
        }
        for (String tag : rawTags) {
            if (tag == null || tag.isBlank()) {
                throw new BadRequestException("Tags must not be null or blank");
            }
            String cleaned = tag.trim().toLowerCase(Locale.ROOT);
            if (cleaned.length() > MAX_TAG_LENGTH) {
                throw new BadRequestException("Tag must be at most " + MAX_TAG_LENGTH + " characters");
            }
            normalized.add(cleaned);
        }
        return normalized;
    }

    static String normalizeSingleTag(String tag) {
        if (tag == null || tag.isBlank()) {
            throw new BadRequestException("Query parameter 'tag' must not be blank");
        }
        String cleaned = tag.trim().toLowerCase(Locale.ROOT);
        if (cleaned.length() > MAX_TAG_LENGTH) {
            throw new BadRequestException("Tag must be at most " + MAX_TAG_LENGTH + " characters");
        }
        return cleaned;
    }
}
