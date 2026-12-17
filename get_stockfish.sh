set -e
mkdir -p app/src/main/jniLibs/arm64-v8a tmp
curl -fL https://github.com/official-stockfish/Stockfish/releases/download/sf_17/stockfish-android-armv8.tar | tar -x -C tmp
cp tmp/stockfish/stockfish-android-armv8 app/src/main/jniLibs/arm64-v8a/libstockfish.so
rm -rf tmp
