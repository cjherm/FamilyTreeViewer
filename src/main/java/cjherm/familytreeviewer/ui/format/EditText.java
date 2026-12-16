package cjherm.familytreeviewer.ui.format;

import cjherm.familytreeviewer.model.EditDescription;
import cjherm.familytreeviewer.texts.Texts;

/** Text of an undo step for the undo and redo tooltips. */
public final class EditText {

    private EditText() {
    }

    public static String of(EditDescription description) {
        if (description instanceof EditDescription.Text t) {
            return t.text();
        }
        if (description instanceof EditDescription.EditPerson p) {
            return Texts.get("undo.editPerson", p.name().isEmpty() ? Texts.get("person.noName") : p.name());
        }
        if (description instanceof EditDescription.RemoveNameDays) {
            return Texts.get("undo.removeNameDays");
        }
        EditDescription.PlaceCoordinates c = (EditDescription.PlaceCoordinates) description;
        return c.place() != null
                ? Texts.get("undo.coordinatesOne", c.place())
                : Texts.get("undo.coordinatesMany", c.count());
    }
}
