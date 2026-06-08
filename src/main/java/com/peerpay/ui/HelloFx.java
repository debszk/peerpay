package com.peerpay.ui;

import javafx.application.Application;
import javafx.scene.Scene;
import javafx.scene.control.Label;
import javafx.stage.Stage;

public class HelloFx extends Application {
    @Override
    public void start(Stage stage) {
        stage.setTitle("HelloFX Test Window");
        stage.setScene(new Scene(new Label("JavaFX is working"), 320, 160));
        stage.setAlwaysOnTop(true);
        stage.centerOnScreen();
        stage.show();
    }

    public static void main(String[] args) {
        launch(args);
    }
}
