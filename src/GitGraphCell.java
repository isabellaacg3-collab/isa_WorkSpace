import javafx.scene.canvas.Canvas;
import javafx.scene.canvas.GraphicsContext;
import javafx.scene.control.ListCell;
import javafx.scene.control.Label;
import javafx.scene.layout.HBox;
import javafx.scene.paint.Color;
import javafx.geometry.Pos;
import javafx.geometry.Insets;

public class GitGraphCell extends ListCell<GitGraphRow> {
    private static final double ROW_HEIGHT = 40;
    private static final double COLUMN_SPACING = 24;
    private static final double PADDING = 12;
    private static final double RADIUS = 5;

    private final Canvas canvas = new Canvas(120, ROW_HEIGHT);
    private final Label subjectLabel = new Label();
    private final HBox row = new HBox(12);

    public GitGraphCell() {
        row.getChildren().addAll(canvas, subjectLabel);
        row.setAlignment(Pos.CENTER_LEFT);
        setPadding(Insets.EMPTY);
    }
    @Override
    protected void updateItem(GitGraphRow item, boolean empty) {
        super.updateItem(item, empty);

        if (empty || item == null) {
            setText(null);
            setGraphic(null);
            return;
        }

        int index = getIndex();
        GitGraphRow previous = null;
        if (index > 0) {
            previous = getListView().getItems().get(index - 1);
        }

        drawGraph(item,previous);

        subjectLabel.setText(item.getCommit().getSubject());

        setGraphic(row);
    }
    private double getX(int column) {
        return PADDING + COLUMN_SPACING * column;
    }
    private void drawGraph(GitGraphRow current, GitGraphRow previous) {
        GraphicsContext gc = canvas.getGraphicsContext2D();
        gc.clearRect(0, 0, canvas.getWidth(), canvas.getHeight());

        double centerY = ROW_HEIGHT / 2;

        gc.setStroke(Color.GRAY);
        gc.setLineWidth(2);
        if (previous != null) {
            for (GitGraphLine line : previous.getLines()) {
                double fromX = getX(line.getFromColumn());
                double toX = getX(line.getToColumn());
                double midX = (fromX + toX) / 2;

                gc.strokeLine(midX, 0, toX, centerY);
            }
        }
        for (GitGraphLine line : current.getLines()) {
            double fromX = getX(line.getFromColumn());
            double toX = getX(line.getToColumn());
            double midX = (fromX + toX) / 2;

            gc.strokeLine(fromX, centerY, midX, ROW_HEIGHT);
        }

        double x = getX(current.getColumn());
        gc.setFill(Color.DODGERBLUE);
        gc.fillOval(x - RADIUS,centerY - RADIUS,RADIUS * 2,RADIUS * 2);
    }
}