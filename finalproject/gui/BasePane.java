package finalproject;

import javafx.geometry.Insets;
import javafx.scene.layout.VBox;

/** Base class of every screen: a padded VBox that can reload its data. */
public abstract class BasePane extends VBox {

    protected BasePane() {
        setSpacing(10);
        setPadding(new Insets(12));
    }

    /** Reload the data shown on this screen. */
    public abstract void refresh();
}
