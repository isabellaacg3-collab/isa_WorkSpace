package git.ui;

import javafx.scene.control.ListView;
import javafx.scene.control.Label;

class DiffView extends ListView<String> {
    public DiffView() {
        setPlaceholder(new Label("请选择文件查看差异"));
        setCellFactory(list -> new DiffCell());
    }
    public void clear(){
        getItems().clear();
    }
    public void setText(String text) {
        if (text == null || text.isEmpty()) {
            clear();
            return;
        }

        String[] lines = text.split("\\R");
        getItems().setAll(lines);
    }
}