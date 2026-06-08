package com.peerpay.ui;

import javafx.beans.binding.Bindings;
import javafx.beans.property.DoubleProperty;
import javafx.beans.property.SimpleDoubleProperty;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.layout.*;

public class CalendarLayoutFactory {

    public static Parent buildCalendarPage(Node calendarView,
                                           Node timelineView,
                                           Node detailsView) {

        StackPane root = new StackPane();
        root.setPadding(new Insets(24));
        root.setAlignment(Pos.CENTER);
        root.setStyle("-fx-background-color: #050509;");

        BorderPane frame = new BorderPane();
        frame.setPrefSize(1280, 720);
        frame.setMaxSize(Region.USE_PREF_SIZE, Region.USE_PREF_SIZE);
        root.getChildren().add(frame);

        GridPane grid = new GridPane();
        grid.setHgap(16);
        grid.setVgap(16);
        grid.setPadding(new Insets(16));

        ColumnConstraints colCalendar = new ColumnConstraints();
        colCalendar.setPercentWidth(30);
        ColumnConstraints colTimeline = new ColumnConstraints();
        colTimeline.setPercentWidth(40);
        ColumnConstraints colDetails = new ColumnConstraints();
        colDetails.setPercentWidth(30);

        grid.getColumnConstraints().addAll(colCalendar, colTimeline, colDetails);

        VBox c1 = wrap(calendarView);
        VBox c2 = wrap(timelineView);
        VBox c3 = wrap(detailsView);

        grid.add(c1, 0, 0);
        grid.add(c2, 1, 0);
        grid.add(c3, 2, 0);

        grid.prefWidthProperty().bind(frame.widthProperty());
        grid.prefHeightProperty().bind(frame.heightProperty());
        frame.setCenter(grid);

        DoubleProperty scale = new SimpleDoubleProperty(1);
        scale.bind(Bindings.min(
                root.widthProperty().subtract(48).divide(1280),
                root.heightProperty().subtract(48).divide(720)
        ));

        frame.scaleXProperty().bind(scale);
        frame.scaleYProperty().bind(scale);

        return root;
    }

    private static VBox wrap(Node n) {
        VBox box = new VBox(n);
        box.setPadding(new Insets(12));
        box.setSpacing(8);
        box.setStyle("-fx-background-color: #101320; -fx-background-radius: 16;");
        VBox.setVgrow(n, Priority.ALWAYS);
        return box;
    }
}
