import Foundation
import AVFoundation
import AppKit
let args = CommandLine.arguments
let asset = AVURLAsset(url: URL(fileURLWithPath: args[1]))
let duration = CMTimeGetSeconds(asset.duration)
let output = args[2]
try FileManager.default.createDirectory(atPath: output, withIntermediateDirectories: true)
let generator = AVAssetImageGenerator(asset: asset)
generator.appliesPreferredTrackTransform = true
generator.maximumSize = CGSize(width: 540, height: 960)
generator.requestedTimeToleranceBefore = .zero
generator.requestedTimeToleranceAfter = .zero
let step = args.count > 3 ? Double(args[3])! : 2
print("Duration \(duration) seconds; interval \(step)")
var t = 0.0
while t < duration {
    do {
        let cg = try generator.copyCGImage(at: CMTime(seconds: t, preferredTimescale: 600), actualTime: nil)
        let rep = NSBitmapImageRep(cgImage: cg)
        try rep.representation(using: .jpeg, properties: [.compressionFactor: 0.78])!.write(to: URL(fileURLWithPath: String(format: "%@/%05d.jpg", output, Int(t * 10))))
    } catch { print("Failed \(t): \(error)") }
    t += step
}
