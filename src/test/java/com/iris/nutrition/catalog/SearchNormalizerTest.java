package com.iris.nutrition.catalog;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class SearchNormalizerTest {

    @Test
    void foldsCommonRomanisationVariants() {
        assertThat(SearchNormalizer.normalize("Daal")).isEqualTo(SearchNormalizer.normalize("dal"));
        assertThat(SearchNormalizer.normalize("Dhal")).isEqualTo(SearchNormalizer.normalize("dal"));
        assertThat(SearchNormalizer.normalize("Paneer")).isEqualTo(SearchNormalizer.normalize("panir"));
        assertThat(SearchNormalizer.normalize("Chawal")).isEqualTo(SearchNormalizer.normalize("chaval"));
        assertThat(SearchNormalizer.normalize("Bhindi")).isEqualTo(SearchNormalizer.normalize("bindi"));
        assertThat(SearchNormalizer.normalize("Aloo")).isEqualTo(SearchNormalizer.normalize("alu"));
    }

    @Test
    void stripsPunctuationAndAccents() {
        assertThat(SearchNormalizer.normalize("Hot tea (Garam Chai)")).isEqualTo("hot tea garam chai");
        assertThat(SearchNormalizer.normalize("Crème brûlée")).isEqualTo("creme brulee".replace("ee", "i"));
    }

    @Test
    void indexTextAddsEverydayNamesWithoutDuplicates() {
        String indexed = SearchNormalizer.indexText("Boiled rice (Uble chawal)");
        assertThat(indexed).startsWith("boiled rice uble chaval").contains("plain rice").contains("steamed rice");
        assertThat(indexed.split("chaval", -1)).hasSize(2); // not added twice

        assertThat(SearchNormalizer.indexText("Chapati/Roti")).isEqualTo("chapati roti fulka fulka roti");
    }
}
