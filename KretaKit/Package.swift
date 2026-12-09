// swift-tools-version: 6.0
import PackageDescription

let package = Package(
    name: "KretaKit",
    defaultLocalization: "hu",
    platforms: [.iOS(.v18), .macOS(.v15)],
    products: [
        .library(name: "KretaKit", targets: ["KretaKit"]),
    ],
    targets: [
        .target(name: "KretaKit"),
        .testTarget(
            name: "KretaKitTests",
            dependencies: ["KretaKit"],
            resources: [.copy("Fixtures")]
        ),
    ],
    swiftLanguageModes: [.v5]
)
