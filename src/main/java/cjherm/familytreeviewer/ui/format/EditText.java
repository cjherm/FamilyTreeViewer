package cjherm.familytreeviewer.ui.format;

import cjherm.familytreeviewer.model.EditDescription;
import cjherm.familytreeviewer.model.MediaType;
import cjherm.familytreeviewer.texts.Texts;
import cjherm.familytreeviewer.ui.common.MediaTiles;

/** Text of an undo step for the undo and redo tooltips. */
public final class EditText {

    private EditText() {
    }

    public static String of(EditDescription description) {
        if (description instanceof EditDescription.Media m) {
            return media(m);
        }
        if (description instanceof EditDescription.EditPerson p) {
            return Texts.get("undo.editPerson", p.name().isEmpty() ? Texts.get("person.noName") : p.name());
        }
        if (description instanceof EditDescription.AddPerson p) {
            return Texts.get("undo.addPerson", nameOrPlaceholder(p.name()));
        }
        if (description instanceof EditDescription.DeletePerson p) {
            return Texts.get("undo.deletePerson", nameOrPlaceholder(p.name()));
        }
        if (description instanceof EditDescription.ImportChronicle i) {
            return Texts.get("undo.importChronicle", i.name());
        }
        if (description instanceof EditDescription.RemoveNameDays) {
            return Texts.get("undo.removeNameDays");
        }
        if (description instanceof EditDescription.ChroniclePreferencesChanged) {
            return Texts.get("undo.chroniclePreferences");
        }
        EditDescription.PlaceCoordinates c = (EditDescription.PlaceCoordinates) description;
        return c.place() != null
                ? Texts.get("undo.coordinatesOne", c.place())
                : Texts.get("undo.coordinatesMany", c.count());
    }

    private static String nameOrPlaceholder(String name) {
        return name.isEmpty() ? Texts.get("person.noName") : name;
    }

    private static String media(EditDescription.Media m) {
        boolean image = m.type() == MediaType.IMAGE;
        String name = m.name() == null ? Texts.get("person.unknown", m.personId())
                : m.name().isEmpty() ? Texts.get("person.noName") : m.name();
        return switch (m.change()) {
            case ADD -> Texts.count("undo.addMedia", m.count());
            case RELINK -> Texts.count("undo.relinkMedia", m.count());
            case REMOVE -> image ? Texts.get("imageWindow.remove") : Texts.get("player.remove", typeName(m.type()));
            case TITLE -> Texts.get(image ? "undo.imageTitle" : "undo.mediaTitle");
            case DETAILS -> Texts.get("undo.mediaDetails");
            case TURN -> Texts.get(image ? "undo.turnImage" : "undo.turnVideo");
            case TAG -> Texts.get("undo.tagOnImage", name);
            case LINK -> image ? Texts.get("undo.linkWithImage", name)
                    : Texts.get("undo.linkWithMedia", name, typeName(m.type()));
            case MOVE_TAG -> Texts.get("undo.moveTag", name);
            case CHANGE_TAG -> Texts.get("undo.changeTag", name);
            case REMOVE_TAG -> Texts.get("undo.removeTag", name);
            case REMOVE_LINK -> Texts.get("undo.removeLink", name);
            case TIME -> Texts.get("undo.mediaTime", name);
            case REMOVE_TIME -> Texts.get("undo.removeMediaTime", name);
            case SET_PORTRAIT -> Texts.get("undo.setPortrait", name);
            case REMOVE_PORTRAIT -> Texts.get("undo.removePortrait", name);
        };
    }

    /** "Audio" or "Video" (or "Medium" if unknown). */
    private static String typeName(MediaType type) {
        return type == null ? Texts.get("export.mediumName") : MediaTiles.typeName(type);
    }
}
