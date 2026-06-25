APP_NAME := Roundstage.app
EXECUTABLE := Roundstage
BUILD_DIR := .build
APP_BUNDLE := $(BUILD_DIR)/$(APP_NAME)
CONTENTS := $(APP_BUNDLE)/Contents
MACOS_DIR := $(CONTENTS)/MacOS
RESOURCES_DIR := $(CONTENTS)/Resources
INSTALL_DIR := $(HOME)/Library/Input Methods
INSTALLED_APP := $(INSTALL_DIR)/$(APP_NAME)
SOURCES := $(shell find Sources/RoundstageInputMethod -name '*.swift' | sort)
SWIFT_FLAGS := -swift-version 5 -target arm64-apple-macos14.0 -framework Cocoa -framework InputMethodKit -framework Carbon -framework ScreenCaptureKit -framework Vision
LOCAL_SECRETS := $(wildcard LocalSecrets.xcconfig)

.PHONY: build install open-settings uninstall clean

build: $(APP_BUNDLE)

$(APP_BUNDLE): $(SOURCES) Resources/Info.plist $(LOCAL_SECRETS)
	rm -rf "$(APP_BUNDLE)"
	mkdir -p "$(MACOS_DIR)" "$(RESOURCES_DIR)"
	cp Resources/Info.plist "$(CONTENTS)/Info.plist"
	api_key="$$(awk -F '=' '/^[[:space:]]*ROUNDSTAGE_MODEL_API_KEY[[:space:]]*=/{ value=$$2; sub(/^[ \t]+/, "", value); sub(/[ \t\r]+$$/, "", value); print value }' LocalSecrets.xcconfig 2>/dev/null | tail -n 1)"; \
	plutil -replace RoundstageDefaultModelApiKey -string "$$api_key" "$(CONTENTS)/Info.plist"
	swiftc $(SWIFT_FLAGS) $(SOURCES) -o "$(MACOS_DIR)/$(EXECUTABLE)"
	codesign --force --sign - --timestamp=none "$(APP_BUNDLE)"

install: build
	mkdir -p "$(INSTALL_DIR)"
	rm -rf "$(INSTALLED_APP)"
	cp -R "$(APP_BUNDLE)" "$(INSTALLED_APP)"
	/System/Library/Frameworks/CoreServices.framework/Frameworks/LaunchServices.framework/Support/lsregister -f "$(INSTALLED_APP)"
	@echo "Installed to $(INSTALLED_APP)"
	@echo "Open System Settings > Keyboard > Text Input > Edit, then add Roundstage."

open-settings:
	open "$(INSTALLED_APP)" --args --settings

uninstall:
	rm -rf "$(INSTALLED_APP)"
	@echo "Removed $(INSTALLED_APP)"

clean:
	rm -rf "$(BUILD_DIR)"
