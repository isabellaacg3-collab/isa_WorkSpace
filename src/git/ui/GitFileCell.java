package git.ui;

import git.GitFileStatus;

import javafx.scene.control.ListCell;
import javafx.scene.control.Label;
import javafx.scene.layout.HBox;
import javafx.scene.paint.Color;

class GitFileCell extends ListCell<GitFileStatus> {
    private final Label indexLabel = new Label();
    private final Label workTreeLabel = new Label();
    private final Label pathLabel = new Label();
    private final HBox row = new HBox(12);
    public GitFileCell() {
        indexLabel.setMinWidth(24);
        indexLabel.setPrefWidth(24);

        workTreeLabel.setMinWidth(24);
        workTreeLabel.setPrefWidth(24);

        row.getChildren().addAll(indexLabel, workTreeLabel, pathLabel);
    }
    @Override
    protected void updateItem(GitFileStatus item, boolean empty) {
        super.updateItem(item, empty);
        if (empty || item == null) {
            setText(null);
            setGraphic(null);
            return;
        }
        indexLabel.setText(String.valueOf(item.getIndexStatus()));
        workTreeLabel.setText(String.valueOf(item.getWorkTreeStatus()));
        pathLabel.setText(item.getDisplayPath());

        indexLabel.setTextFill(getStatusColor(item.getIndexStatus()));
        workTreeLabel.setTextFill(getStatusColor(item.getWorkTreeStatus()));

        setText(null);
        setGraphic(row);
    }
    private Color getStatusColor(char status) {
        return switch (status) {
            case 'A' -> Color.GREEN;
            case 'M' -> Color.DARKORANGE;
            case 'D' -> Color.RED;
            case 'R' -> Color.BLUE;
            case '?' -> Color.PURPLE;
            case 'U' -> Color.DARKRED;
            default -> Color.GRAY;
        };
    }
}