package git.graph;

import javafx.scene.canvas.Canvas;
import javafx.scene.canvas.GraphicsContext;
import javafx.scene.control.TableCell;
import javafx.scene.paint.Color;
import javafx.geometry.Pos;
import javafx.geometry.Insets;

public class GitGraphCell extends TableCell<GitGraphRow, GitGraphRow> {
    private static final double ROW_HEIGHT = 40;
    private static final double COLUMN_SPACING = 24;
    private static final double PADDING = 12;
    private static final double RADIUS = 5;

    private final Canvas canvas = new Canvas(120, ROW_HEIGHT);

    public GitGraphCell() {
        setAlignment(Pos.CENTER_LEFT);
        setPadding(Insets.EMPTY);
        canvas.widthProperty().bind(widthProperty());
        canvas.widthProperty().addListener(
                (observable, oldValue, newValue) -> redraw()
        );
    }
    @Override
    protected void updateItem(GitGraphRow item, boolean empty) {
        super.updateItem(item, empty);

        if (empty || item == null) {
            setText(null);
            setGraphic(null);
            return;
        }
        redraw();

        setGraphic(canvas);
    }
    private void redraw() {
        GitGraphRow item = getItem();
        if (isEmpty() || item == null || getTableView() == null) {
            return;
        }

        int index = getIndex();
        var rows = getTableView().getItems();
        if (rows == null || index < 0 || index >= rows.size() || rows.get(index) != item) {
            canvas.getGraphicsContext2D().clearRect(0, 0, canvas.getWidth(), ROW_HEIGHT);
            return;
        }
        GitGraphRow previous = null;
        if (index > 0) {
            previous = rows.get(index - 1);
        }

        drawGraph(item,previous);
    }
    public static double requiredWidth(int lanes) {
        return PADDING * 2 + COLUMN_SPACING * (lanes - 1);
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