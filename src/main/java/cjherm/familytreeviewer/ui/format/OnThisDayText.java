package cjherm.familytreeviewer.ui.format;

import cjherm.familytreeviewer.model.OnThisDay;
import cjherm.familytreeviewer.texts.Texts;

/** Sentences for {@link OnThisDay}, e.g. "80 years ago today, Heinrich and Anna Müller got married". */
public final class OnThisDayText {

    private OnThisDayText() {
    }

    public static String of(OnThisDay entry) {
        String name = PersonFormat.couple(entry.persons());
        int years = entry.years();
        boolean couple = entry.persons().size() > 1;
        return switch (entry.kind()) {
            case BIRTHDAY -> Texts.count("onThisDay.birthday", years, name);
            case BIRTHDAY_DECEASED -> Texts.count("onThisDay.birthdayDeceased", years, name);
            case BORN -> Texts.count("onThisDay.born", years, name);
            case MARRIAGE -> Texts.count(couple ? "onThisDay.marriage" : "onThisDay.marriageOne", years, name);
            case ENGAGEMENT -> Texts.count(couple ? "onThisDay.engagement" : "onThisDay.engagementOne", years, name);
            case BAPTISM -> Texts.count("onThisDay.baptism", years, name);
            case FIRST_COMMUNION -> Texts.count("onThisDay.firstCommunion", years, name);
            case CONFIRMATION -> Texts.count("onThisDay.confirmation", years, name);
            case DEATH -> Texts.count("onThisDay.death", years, name);
            case NAME_DAY -> Texts.get("onThisDay.nameDay", name);
        };
    }

}
