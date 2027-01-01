package finalproject;

import java.util.ArrayList;
import java.util.List;
import javafx.scene.control.Tab;
import javafx.scene.control.TabPane;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;

/** A screen made of several sub-screens shown as tabs. */
public class TabbedPane extends BasePane {

    protected final TabPane tabs = new TabPane();
    private final List<BasePane> panes = new ArrayList<>();

    protected TabbedPane() {
        setPadding(new javafx.geometry.Insets(0));
        tabs.setTabClosingPolicy(TabPane.TabClosingPolicy.UNAVAILABLE);
        VBox.setVgrow(tabs, Priority.ALWAYS);
        getChildren().add(tabs);
        tabs.getSelectionModel().selectedItemProperty().addListener((o, a, b) -> {
            if (b != null && b.getContent() instanceof BasePane) {
                ((BasePane) b.getContent()).refresh();
            }
        });
    }

    protected void addTab(String name, BasePane pane) {
        tabs.getTabs().add(new Tab(name, pane));
        panes.add(pane);
    }

    @Override
    public void refresh() {
        for (BasePane p : panes) {
            p.refresh();
        }
    }
}
