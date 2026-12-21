package git.ui;

import javafx.scene.control.ListCell;
import javafx.scene.paint.Color;
import javafx.scene.text.Font;

class DiffCell extends ListCell<String> {
    public DiffCell() {
        setFont(Font.font("Consolas", 14));
    }
    @Override
    protected void updateItem(String item, boolean empty) {
        super.updateItem(item, empty);

        if (empty || item == null) {
            setText(null);
            return;
        }

        setText(item);
        setTextFill(getLineColor(item));
    }
    private Color getLineColor(String line) {
        if (line.startsWith("@@")) {
            return Color.BLUE;
        }
        if(line.startsWith("+++ ") || line.startsWith("--- ")) {
            return Color.GRAY;
        }
        if(line.startsWith("+")){
            return Color.GREEN;
        }
        if(line.startsWith("-")){
            return Color.RED;
        }

        return Color.BLACK;
    }
}