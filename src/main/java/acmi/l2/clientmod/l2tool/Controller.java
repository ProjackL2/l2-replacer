/*
 * Copyright (c) 2016 acmi
 *
 * Permission is hereby granted, free of charge, to any person obtaining a copy
 * of this software and associated documentation files (the "Software"), to deal
 * in the Software without restriction, including without limitation the rights
 * to use, copy, modify, merge, publish, distribute, sublicense, and/or sell
 * copies of the Software, and to permit persons to whom the Software is
 * furnished to do so, subject to the following conditions:
 *
 * The above copyright notice and this permission notice shall be included in
 * all copies or substantial portions of the Software.
 *
 * THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR
 * IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY,
 * FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE
 * AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER
 * LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM,
 * OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN
 * THE SOFTWARE.
 */
package acmi.l2.clientmod.l2tool;

import acmi.l2.clientmod.io.*;
import acmi.l2.clientmod.io.RandomAccessFile;
import static acmi.l2.clientmod.io.ByteUtil.compactIntToByteArray;
import acmi.l2.clientmod.l2tool.img.*;
import acmi.l2.clientmod.l2tool.audio.*;
import acmi.l2.clientmod.l2tool.swf.*;
import acmi.l2.clientmod.l2tool.textureview.TextureView;
import acmi.l2.clientmod.texconv.ConvertTool;
import acmi.util.AutoCompleteComboBox;

import javafx.application.Platform;
import javafx.beans.binding.Bindings;
import javafx.beans.binding.BooleanBinding;
import javafx.beans.property.ObjectProperty;
import javafx.beans.property.SimpleObjectProperty;
import javafx.beans.property.SimpleStringProperty;
import javafx.beans.property.StringProperty;
import javafx.concurrent.Task;
import javafx.fxml.FXML;
import javafx.fxml.FXMLLoader;
import javafx.fxml.Initializable;
import javafx.scene.Scene;
import javafx.scene.control.*;
import javafx.scene.image.Image;
import javafx.scene.layout.StackPane;
import javafx.stage.FileChooser;
import javafx.stage.Stage;

import java.awt.image.BufferedImage;
import java.io.*;
import java.net.URL;
import java.nio.ByteBuffer;
import java.nio.charset.Charset;
import java.util.HashSet;
import java.util.Optional;
import java.util.ResourceBundle;
import java.util.Set;
import java.util.concurrent.ForkJoinPool;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicInteger;

import static acmi.l2.clientmod.io.BufferUtil.getCompactInt;
import static acmi.l2.clientmod.io.ByteUtil.sizeOfCompactInt;
import static javafx.collections.FXCollections.sort;

public class Controller implements Initializable {
    private static final String KEY_PKG_INITIAL_DIRECTORY = "utx_initial_directory";
    private static final String KEY_UED_INITIAL_DIRECTORY = "ued_initial_directory";
    private static final String KEY_IMAGE_INITIAL_DIRECTORY = "image_initial_directory";
    private static final String KEY_EXPORT_INITIAL_DIRECTORY = "export_initial_directory";

    private L2Tool application;

    private final StringProperty resInitialDirectory = new SimpleStringProperty(L2Tool.getPrefs().get(KEY_IMAGE_INITIAL_DIRECTORY, null));
    @FXML
    private TextField resPath;
    private final ObjectProperty<Resource> resProperty = new SimpleObjectProperty<>();

    private final StringProperty pkgInitialDirectory = new SimpleStringProperty(L2Tool.getPrefs().get(KEY_PKG_INITIAL_DIRECTORY, null));
    private final StringProperty pkgPathProperty = new SimpleStringProperty();
    @FXML
    private TextField pkgPath;
    @FXML
    private ComboBox<MipMapInfo> resourcesList;
    @FXML
    private Button resourceInfo;
    @FXML
    private Button toUED;
    @FXML
    private Button set;
    @FXML
    private final ObjectProperty<MipMapInfo> textureInfoProperty = new SimpleObjectProperty<>();
    @FXML
    private Button export;
    private final StringProperty exportInitialDirectory = new SimpleStringProperty(L2Tool.getPrefs().get(KEY_EXPORT_INITIAL_DIRECTORY, null));
    private final StringProperty uedInitialDirectory = new SimpleStringProperty(L2Tool.getPrefs().get(KEY_UED_INITIAL_DIRECTORY, null));
    @FXML
    private Button view;

    @FXML
    private ProgressIndicator progress;

    private static final Set<Resource.Format> SUPPORTED_IMG_FORMATS = new HashSet<Resource.Format>() {{
        add(Resource.Format.RGBA8);
        add(Resource.Format.DXT1);
        add(Resource.Format.DXT3);
        add(Resource.Format.DXT5);
        add(Resource.Format.G16);
        add(Resource.Format.P8);
        add(Resource.Format.GFX);
    }};

    private Stage textureViewWindow;
    private TextureView textureViewController;
    private Future loadImageTaskFuture;

    public void setApplication(L2Tool application) {
        this.application = application;
    }

    @Override
    public void initialize(URL location, ResourceBundle resources) {
        progress.setVisible(false);

        pkgPath.textProperty().bind(pkgPathProperty);

        resourcesList.disableProperty().bind(pkgPathProperty.isNull());
        toUED.disableProperty().bind(Bindings.createBooleanBinding(() -> pkgPathProperty.get() == null ||
                                                                         pkgPathProperty.get().endsWith("ugx") ||
                                                                         pkgPathProperty.get().endsWith("ogg"), pkgPathProperty));
        BooleanBinding resourceNotSelected = pkgPathProperty.isNull().or(textureInfoProperty.isNull());
        export.disableProperty().bind(resourceNotSelected);
        resourceInfo.disableProperty().bind(resourceNotSelected);
        BooleanBinding imageNotSelected = Bindings.createBooleanBinding(
                () -> pkgPathProperty.get() == null || textureInfoProperty.get() == null || textureInfoProperty.get().isNotImage(),
                pkgPathProperty, textureInfoProperty);
        view.disableProperty().bind(imageNotSelected);
        set.disableProperty().bind(resProperty.isNull().or(textureInfoProperty.isNull()));
        pkgPathProperty.addListener((observableValue, oldPackagePath, newPackagePath) -> {
            resourcesList.getSelectionModel().clearSelection();
            resourcesList.getItems().clear();

            ForkJoinPool.commonPool().execute(() -> {
                Platform.runLater(() -> {
                    progress.setProgress(0);
                    progress.setVisible(true);
                });

                if (newPackagePath.endsWith(".ogg")) {
                    File file = new File(newPackagePath);
                    try (OGGPackage up = new OGGPackage(file, true)) {
                        final MipMapInfo info = new MipMapInfo();
                        int lastDotPos = file.getName().lastIndexOf(".");
                        info.name = file.getName().substring(0, lastDotPos);
                        info.ext = file.getName().substring(lastDotPos + 1);
                        info.format = Resource.Format.OGG;
                        Platform.runLater(() -> resourcesList.getItems().add(info));
                    } catch (final Exception e) {
                        Platform.runLater(() -> showError(e));
                    } finally {
                        Platform.runLater(() -> progress.setVisible(false));
                    }
                }
                else {
                    try (UnrealPackage up = new UnrealPackage(new File(newPackagePath), true)) {
                        int exportSize = up.getExportTable().size();

                        AtomicInteger counter = new AtomicInteger();
                        for (UnrealPackage.ExportEntry ee : up.getExportTable()) {
                            if (ee.getObjectClass() != null)
                                switch (ee.getObjectClass().getObjectFullName()) {
                                    case "Engine.Texture": {
                                        MipMapInfo info = MipMapInfo.getInfo(ee);
                                        if (SUPPORTED_IMG_FORMATS.contains(info.format)) {
                                            if (info.offsets.length > 0)
                                                Platform.runLater(() -> resourcesList.getItems().add(info));
                                        }
                                        break;
                                    }
                                    case "Engine.GFxFlash": {
                                        byte[] raw = ee.getObjectRawData();
                                        ByteBuffer data = ByteBuffer.wrap(raw);

                                        new ResourceProperties().read(up, data);

                                        String ext = up.nameReference(getCompactInt(data)).toLowerCase();
                                        switch (ext) {
                                            case "tga": {
                                                final MipMapInfo info = new MipMapInfo();
                                                info.exportIndex = ee.getIndex();
                                                info.name = ee.getObjectFullName();
                                                info.ext = ext;

                                                int dataLength = getCompactInt(data);

                                                // initial header fields
                                                int idLength = data.get() & 0xff;
                                                int colorMapType = data.get() & 0xff;
                                                int imageType = data.get() & 0xff;

                                                // color map header fields
                                                int firstEntryIndex = data.getShort() & 0xffff;
                                                int colorMapLength = data.getShort() & 0xffff;
                                                byte colorMapEntrySize = data.get();

                                                // TGA image specification fields
                                                int xOrigin = data.getShort() & 0xffff;
                                                int yOrigin = data.getShort() & 0xffff;
                                                int width = data.getShort() & 0xffff;
                                                int height = data.getShort() & 0xffff;
                                                byte pixelDepth = data.get();
                                                byte imageDescriptor = data.get();

                                                info.format = Resource.Format.RGBA8;
                                                info.width = width;
                                                info.height = height;
                                                info.offsets = new int[]{data.position()};
                                                info.sizes = new int[]{raw.length - data.position()};

                                                if (info.offsets.length > 0)
                                                    Platform.runLater(() -> resourcesList.getItems().add(info));
                                                break;
                                            }
                                            case "dds": {
                                                final MipMapInfo info = new MipMapInfo();
                                                info.exportIndex = ee.getIndex();
                                                info.name = ee.getObjectFullName();
                                                info.ext = ext;

                                                byte[] dds = new byte[getCompactInt(data)];
                                                int dataOffset = data.position();
                                                data.get(dds);
                                                ByteBuffer buffer = ByteBuffer.wrap(dds);
                                                DDSImage image = DDSImage.read(buffer);
                                                info.format = DDS.getFormat(image.getCompressionFormat());
                                                info.width = image.getWidth();
                                                info.height = image.getHeight();
                                                DDSImage.ImageInfo[] infos = image.getAllMipMaps();
                                                info.offsets = new int[infos.length];
                                                info.sizes = new int[infos.length];
                                                info.offsets[0] = 128 + dataOffset;
                                                info.sizes[0] = infos[0].getData().limit();
                                                for (int i = 1; i < infos.length; i++) {
                                                    info.offsets[i] = info.offsets[i - 1] + info.sizes[i - 1];
                                                    info.sizes[i] = infos[i].getData().limit();
                                                }
                                                Platform.runLater(() -> resourcesList.getItems().add(info));
                                                break;
                                            }
                                            case "gfx": {
                                                final MipMapInfo info = new MipMapInfo();
                                                info.exportIndex = ee.getIndex();
                                                info.name = ee.getObjectFullName();
                                                info.format = Resource.Format.GFX;
                                                info.ext = ext;
                                                Platform.runLater(() -> resourcesList.getItems().add(info));
                                                break;
                                            }
                                        }

                                        break;
                                    }
                                    default:
                                        //ignore
                                }

                            Platform.runLater(() ->
                                    progress.setProgress((double) counter.incrementAndGet() / exportSize));
                        }

                        Platform.runLater(() -> {
                            sort(resourcesList.getItems(), (o1, o2) ->
                                    o1.name.toLowerCase().compareTo(o2.name.toLowerCase()));

                            AutoCompleteComboBox.autoCompleteComboBox(resourcesList, AutoCompleteComboBox.AutoCompleteMode.CONTAINING);
                        });
                    } catch (final Exception e) {
                        Platform.runLater(() -> showError(e));
                    } finally {
                        Platform.runLater(() -> progress.setVisible(false));
                    }
                }
            });
        });

        textureInfoProperty.bind(Bindings.createObjectBinding(() -> AutoCompleteComboBox.getSelectedItem(resourcesList), resourcesList.getSelectionModel().selectedIndexProperty()));

        resInitialDirectory.addListener((observable, oldValue, newValue) -> L2Tool.getPrefs().put(KEY_IMAGE_INITIAL_DIRECTORY, newValue));
        pkgInitialDirectory.addListener((observable, oldValue, newValue) -> L2Tool.getPrefs().put(KEY_PKG_INITIAL_DIRECTORY, newValue));
        exportInitialDirectory.addListener((observable, oldValue, newValue) -> L2Tool.getPrefs().put(KEY_EXPORT_INITIAL_DIRECTORY, newValue));
        uedInitialDirectory.addListener((observable, oldValue, newValue) -> L2Tool.getPrefs().put(KEY_UED_INITIAL_DIRECTORY, newValue));
    }

    @FXML
    private void selectResource() {
        FileChooser fileChooser = new FileChooser();
        fileChooser.setTitle("Select resource");
        fileChooser.getExtensionFilters().addAll(
                new FileChooser.ExtensionFilter("DXT", "*.dds"),
                new FileChooser.ExtensionFilter("TGA", "*.tga"),
                new FileChooser.ExtensionFilter("BMP", "*.bmp"),
                new FileChooser.ExtensionFilter("GFX", "*.gfx"),
                new FileChooser.ExtensionFilter("OGG", "*.ogg")
        );
        if (resInitialDirectory.get() != null) {
            File dir = new File(resInitialDirectory.get());
            if (dir.exists() && dir.isDirectory())
                fileChooser.setInitialDirectory(dir);
        }

        File file = fileChooser.showOpenDialog(application.getStage());
        if (file == null)
            return;

        resInitialDirectory.set(file.getParent());

        try {
            Resource resource;
            switch (file.getName().substring(file.getName().lastIndexOf('.') + 1)) {
                case "gfx":
                    resource = GFX.loadFromFile(file);
                    break;
                case "ogg":
                    resource = OGG.loadFromFile(file);
                    break;
                case "dds":
                    resource = DDS.loadFromFile(file);
                    break;
                case "tga":
                    resource = TGA.loadFromFile(file);
                    break;
                case "bmp":
                    try (RandomAccessFile raf = new RandomAccessFile(file, true, null)) {
                        raf.setPosition(0x1c);
                        int bpp = raf.readUnsignedShort();
                        switch (bpp) {
                            case 8:
                                resource = P8.loadFromFile(file);
                                break;
                            case 16:
                                resource = G16.loadFromFile(file);
                                break;
                            default:
                                throw new IOException(String.format("%d bit per pixel not supported", bpp));
                        }
                    }
                    break;
                default:
                    throw new IOException("Unknown file format");
            }
            resProperty.setValue(resource);

            if (resource.isImage()) {
                resPath.setText(file.getAbsolutePath() + "[" + resource.getWidth() + "x" + resource.getHeight() + "," + resource.getFormat() + "," + resource.getMipMaps().length + "]");
            } else {
                resPath.setText(file.getAbsolutePath() + "[" + resource.getFormat() + "]");
            }
        } catch (Exception e) {
            showError(e);
        }
    }

    @FXML
    private void selectPackage() {
        FileChooser fileChooser = new FileChooser();
        fileChooser.setTitle("Select Package");
        fileChooser.getExtensionFilters().addAll(
                new FileChooser.ExtensionFilter("Unreal package", "*.utx", "*.ugx"),
                new FileChooser.ExtensionFilter("OGG package(vorbis)", "*.ogg"),
                new FileChooser.ExtensionFilter("All files", "*.*"));
        if (pkgInitialDirectory.get() != null) {
            File file = new File(pkgInitialDirectory.get());
            if (file.exists() && file.isDirectory())
                fileChooser.setInitialDirectory(file);
        }

        File file = fileChooser.showOpenDialog(application.getStage());
        if (file == null)
            return;

        pkgInitialDirectory.set(file.getParent());

        if (file.getName().endsWith(".ogg")) {
            try (OGGPackage pkgFile = new OGGPackage(file, true)) {
                pkgPathProperty.setValue(file.getAbsolutePath());
            } catch (Exception e) {
                showError(e);
            }
        }
        else {
            try (UnrealPackage pkgFile = new UnrealPackage(file, true)) {
                pkgPathProperty.setValue(file.getAbsolutePath());
            } catch (Exception e) {
                showError(e);
            }
        }
    }

    @FXML
    private void showResourceInfo() throws Exception {
        switch (textureInfoProperty.get().format) {
            case RGBA8:
            case DXT1:
            case DXT3:
            case DXT5:
            case G16:
            case P8:
                show(Alert.AlertType.INFORMATION,
                        "Texture info",
                        this.textureInfoProperty.get().name,
                        "Format:\t\t" + this.textureInfoProperty.get().format +
                                "\nMipMaps:\t\t" + this.textureInfoProperty.get().offsets.length +
                                "\nWidth:\t\t" + this.textureInfoProperty.get().width +
                                "\nHeight:\t\t" + this.textureInfoProperty.get().height);
                break;
            case GFX:
                show(Alert.AlertType.INFORMATION,
                        "Resource info",
                        this.textureInfoProperty.get().name,
                        "Format:\t\t" + this.textureInfoProperty.get().format);
                break;
            case OGG:
                show(Alert.AlertType.INFORMATION,
                        "Resource info",
                        this.textureInfoProperty.get().name,
                        "Format:\t\t" + this.textureInfoProperty.get().format);
                break;
            default:
                throw new Exception("Unsupported format " + textureInfoProperty.get().format);
        }
    }

    @FXML
    private void showTexture() {
        if (textureInfoProperty.get().isNotImage())
            return;

        if (textureViewWindow == null) {
            try {
                FXMLLoader loader = new FXMLLoader(getClass().getResource("textureview/view.fxml"));
                StackPane pane = loader.load();

                textureViewController = loader.getController();
                textureInfoProperty.addListener((observable, oldValue, newValue) -> {
                    if (!textureViewWindow.isShowing())
                        return;

                    if (newValue == null) {
                        textureViewController.imageProperty().setValue(null);
                        return;
                    }

                    if (!loadImageTaskFuture.isDone())
                        loadImageTaskFuture.cancel(false);
                    loadImageTaskFuture = ForkJoinPool.commonPool().submit(new LoadUtxImageTask(textureViewController));
                });

                textureViewWindow = new Stage();
                textureViewWindow.getIcons().add(new Image(getClass().getResourceAsStream("L2Tool.png")));
                textureViewWindow.setScene(new Scene(pane));
                textureViewWindow.titleProperty().bind(Bindings.createStringBinding(() -> Optional.ofNullable(textureInfoProperty.get()).map(o -> o.name).orElse(""), textureInfoProperty));
            } catch (IOException e) {
                showError(e);
            }
        }

        if (textureViewWindow.isShowing()) {
            textureViewWindow.close();
        } else {
            textureViewWindow.show();
            loadImageTaskFuture = ForkJoinPool.commonPool().submit(new LoadUtxImageTask(textureViewController));
        }
    }

    private BufferedImage loadResource() throws Exception {
        try (UnrealPackage utx = new UnrealPackage(new File(pkgPathProperty.get()), true)) {
            UnrealPackage.ExportEntry texture = utx.getExportTable().get(textureInfoProperty.get().exportIndex);
            byte[] raw = texture.getObjectRawData();
            switch (textureInfoProperty.get().format) {
                case RGBA8:
                    return TGA.createFromData(raw, textureInfoProperty.get()).getMipMaps()[0];
                case DXT1:
                case DXT3:
                case DXT5:
                    return DDS.createFromData(raw, textureInfoProperty.get()).getMipMaps()[0];
                case G16:
                    return G16.createFromData(raw, textureInfoProperty.get()).getMipMaps()[0];
                case P8:
                    return P8.createFromData(raw, textureInfoProperty.get()).getMipMaps()[0];
                default:
                    throw new Exception("Unsupported format " + textureInfoProperty.get().format);
            }
        }
    }

    private class LoadUtxImageTask extends Task<BufferedImage> {
        LoadUtxImageTask(TextureView controller) {
            this.setOnSucceeded(event -> controller.imageProperty().setValue(this.getValue()));
            this.setOnFailed(event -> {
                //noinspection ThrowableResultOfMethodCallIgnored
                Throwable e = event.getSource().getException();
                if (e != null) {
                    showError(e);
                } else {
                    show(Alert.AlertType.ERROR, "Error", null, "Couldn't load image");
                }
            });
        }

        @Override
        protected BufferedImage call() throws Exception {
            try {
                return loadResource();
            } catch (Exception e) {
                setException(e);
            }
            return null;
        }
    }

    @FXML
    private void exportResource() {
        if (pkgPathProperty.get().endsWith(".ogg")) {
            File file = new File(pkgPathProperty.get());
            try (OGGPackage ogg = new OGGPackage(new File(pkgPathProperty.get()), false)) {
                FileChooser fileChooser = new FileChooser();
                fileChooser.setTitle("Save OGG");
                if (exportInitialDirectory.getValue() == null)
                    exportInitialDirectory.setValue(pkgInitialDirectory.get());

                fileChooser.getExtensionFilters().add(new FileChooser.ExtensionFilter("Audio OGG", "*.ogg"));

                File dir = new File(exportInitialDirectory.get());
                if (dir.exists() && dir.isDirectory())
                    fileChooser.setInitialDirectory(dir);
                fileChooser.setInitialFileName(textureInfoProperty.get().name + "." + fileChooser.getExtensionFilters().get(0).getExtensions().get(0).substring(2));

                final File outputFile = fileChooser.showSaveDialog(application.getStage());
                if (outputFile == null)
                    return;
                exportInitialDirectory.setValue(outputFile.getParent());

                OGG fileToConvert = OGG.loadFromFile(file);
                fileToConvert.getData()[0][0] = 'O';
                fileToConvert.getData()[0][1] = 'g';
                fileToConvert.getData()[0][2] = 'g';
                fileToConvert.getData()[0][3] = 'S';
                fileToConvert.write(outputFile);
            } catch (Exception e) {
                showError(e);
            }
        }
        else {
            try (UnrealPackage utx = new UnrealPackage(new File(pkgPathProperty.get()), true)) {
                MipMapInfo info = textureInfoProperty.get();

                FileChooser fileChooser = new FileChooser();
                fileChooser.setTitle("Save " + info.format);
                if (exportInitialDirectory.getValue() == null)
                    exportInitialDirectory.setValue(pkgInitialDirectory.get());
                switch (info.format) {
                    case DXT1:
                    case DXT3:
                    case DXT5:
                        fileChooser.getExtensionFilters().add(new FileChooser.ExtensionFilter("Direct Draw Surface", "*.dds"));
                        break;
                    case RGBA8:
                        fileChooser.getExtensionFilters().add(new FileChooser.ExtensionFilter("32-bit Targa", "*.tga"));
                        break;
                    case G16:
                        fileChooser.getExtensionFilters().add(new FileChooser.ExtensionFilter("16-bit Grayscale BMP", "*.bmp"));
                        break;
                    case P8:
                        fileChooser.getExtensionFilters().add(new FileChooser.ExtensionFilter("8-bit Palettized BMP", "*.bmp"));
                        break;
                    case GFX:
                        fileChooser.getExtensionFilters().add(new FileChooser.ExtensionFilter("Scaleform GFx", "*.gfx"));
                        break;
                }
                File dir = new File(exportInitialDirectory.get());
                if (dir.exists() && dir.isDirectory())
                    fileChooser.setInitialDirectory(dir);
                fileChooser.setInitialFileName(textureInfoProperty.get().name + "." + fileChooser.getExtensionFilters().get(0).getExtensions().get(0).substring(2));

                final File file = fileChooser.showSaveDialog(application.getStage());
                if (file == null)
                    return;
                exportInitialDirectory.setValue(file.getParent());

                UnrealPackage.ExportEntry resource = utx.getExportTable().get(info.exportIndex);
                byte[] raw = resource.getObjectRawData();
                switch (info.format) {
                    case DXT1:
                    case DXT3:
                    case DXT5:
                        DDS.createFromData(raw, info).write(file);
                        break;
                    case RGBA8:
                        TGA.createFromData(raw, info).write(file);
                        break;
                    case G16:
                        G16.createFromData(raw, info).write(file);
                        break;
                    case P8:
                        P8.createFromData(raw, info).write(file);
                        break;
                    case GFX:
                        GFX.createFromData(raw, info).write(file);
                        break;
                }
            } catch (Exception e) {
                showError(e);
            }
        }
    }

    @FXML
    private void replaceResource() {
        MipMapInfo info = textureInfoProperty.get();
        Resource data = resProperty.get();

        if (info.format != data.getFormat()) {
            show(Alert.AlertType.WARNING, "Replace failed", null,
                    "resource format:\t" + data.getFormat() + "\npackage format:\t" + info.format);
            return;
        }

        if (data.isImage()) {
            if (info.width != data.getWidth() || info.height != data.getHeight()) {
                show(Alert.AlertType.WARNING, "Replace failed", null,
                        "img size:\t" + data.getWidth() + "x" + data.getHeight() + "\npackage size:\t" + info.width + "x" + info.height);
                return;
            }

            if (info.offsets.length > data.getMipMaps().length) {
                show(Alert.AlertType.WARNING, "Replace failed", null,
                        "img mipmap count:\t" + data.getMipMaps().length + "\npackage mipmap count:\t" + info.offsets.length);
                return;
            }
        }

        if (info.format == Resource.Format.OGG) {
            File file = new File(pkgPathProperty.get());
            try (OGGPackage ogg = new OGGPackage(file, false)) {
                data.getData()[0][0] = 'L';
                data.getData()[0][1] = '2';
                data.getData()[0][2] = 'S';
                data.getData()[0][3] = 'D';
                data.write(file);
                show(Alert.AlertType.INFORMATION, "Success", null, "Resource " + ogg + " successfully replaced.");
            } catch (Exception e) {
                showError(e);
            }
        }
        else {
            try (UnrealPackage utx = new UnrealPackage(new File(pkgPathProperty.get()), false)) {
                UnrealPackage.ExportEntry resource = utx.getExportTable().get(info.exportIndex);
                byte[] buffer = resource.getObjectRawData();

                if (data.isImage()) {
                    for (int i = 0; i < info.offsets.length; i++) {
                        byte[] replace = null;
                        for (int j = 0; j < data.getMipMaps().length; j++) {
                            if (data.getData()[j].length == info.sizes[i])
                                replace = data.getData()[j];
                        }
                        if (replace == null)
                            throw new Exception("No suitable MipMap found");

                        System.arraycopy(replace, 0, buffer, info.offsets[i], info.sizes[i]);
                    }
                    resource.setObjectRawData(buffer);

                    if (info.format == Resource.Format.P8) {
                        P8 p8 = (P8) data;
                        info.palette = p8.palette;
                        info.palette.writeToUnrealPackage(utx);
                    }
                }
                else if (info.format == Resource.Format.GFX) {
                    int newDataSize = data.getData()[0].length;
                    int size = sizeOfCompactInt(newDataSize);
                    byte[] serialSize = compactIntToByteArray(newDataSize);

                    int offset = 2 + size;
                    byte[] replace = new byte[newDataSize + offset];
                    replace[0] = buffer[0]; // name index
                    replace[1] = buffer[1]; // version ?
                    System.arraycopy(serialSize, 0, replace, 2, serialSize.length);
                    System.arraycopy(data.getData()[0], 0, replace, offset, newDataSize);
                    resource.setObjectRawData(replace);
                }

                show(Alert.AlertType.INFORMATION, "Success", null, "Resource " + resource + " successfully replaced.");
            } catch (Exception e) {
                showError(e);
            }
        }
    }

    @FXML
    private void convertUTX() {
        FileChooser fileChooser = new FileChooser();
        fileChooser.setTitle("Save UTX");
        fileChooser.getExtensionFilters().add(new FileChooser.ExtensionFilter("utx", "*.utx"));
        if (uedInitialDirectory.get() == null)
            uedInitialDirectory.set(pkgInitialDirectory.get());
        File dir = new File(uedInitialDirectory.get());
        if (dir.exists() && dir.isDirectory())
            fileChooser.setInitialDirectory(dir);
        fileChooser.setInitialFileName(new File(pkgPathProperty.get()).getName());

        final File file = fileChooser.showSaveDialog(application.getStage());
        if (file == null)
            return;

        uedInitialDirectory.set(file.getParent());

        String savePath = file.getAbsolutePath();
        if (!savePath.endsWith(".utx"))
            savePath += ".utx";
        final String savePath1 = savePath;
        progress.setProgress(-1);
        progress.setVisible(true);
        ForkJoinPool.commonPool().execute(() -> {
            try (UnrealPackage up = new UnrealPackage(new File(pkgPathProperty.get()), true)) {
                ByteArrayOutputStream baos = new ByteArrayOutputStream();
                ConvertTool.save(up, new File(savePath1), new PrintStream(baos, true, "utf-16le"));
                Platform.runLater(() -> show(Alert.AlertType.INFORMATION, "Convert complete", baos.size() == 0 ? null : "Changelist", baos.size() == 0 ? "No changes." : new String(baos.toByteArray(), Charset.forName("utf-16le"))));
            } catch (Exception e) {
                Platform.runLater(() -> showError(e));
            } finally {
                Platform.runLater(() -> progress.setVisible(false));
            }
        });
    }

    private static void show(Alert.AlertType alertType, String title, String headerText, String contentText) {
        Alert alert = new Alert(alertType);
        alert.setTitle(title);
        alert.setHeaderText(headerText);
        alert.setContentText(contentText);
        alert.show();
    }

    private static void showError(Throwable t) {
        t.printStackTrace();

        while (t.getCause() != null)
            t = t.getCause();

        show(Alert.AlertType.ERROR, t.getClass().getSimpleName(), null, trimMessage(t.getMessage()));
    }

    private static String trimMessage(String s) {
        return s == null ? null : s.substring(0, Math.min(160, s.length()));
    }
}
