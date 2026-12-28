// swift-tools-version:5.9
import PackageDescription

let package = Package(
    name: "RotinaCore",
    platforms: [.iOS(.v17), .macOS(.v14)],
    products: [.library(name: "RotinaCore", targets: ["RotinaCore"])],
    targets: [
        .target(name: "RotinaCore"),
        .testTarget(name: "RotinaCoreTests", dependencies: ["RotinaCore"]),
    ]
)
