Offline wake-word assets for Hey Assistant

Runtime: sherpa-onnx v2.0.2 (Apache-2.0)
Model: sherpa-onnx-kws-zipformer-gigaspeech-3.3M-2024-01-01 (Apache-2.0)
Model source: https://github.com/k2-fsa/sherpa-onnx/releases/tag/kws-models
Runtime source: https://github.com/k2-fsa/sherpa-onnx/releases/tag/v2.0.2

The int8 model files and keyword tokens are packaged for on-device inference.
The supported wake phrases are Hey Assistant, Hello Assistant, and Wake up
Assistant. Their keyword tokens use pieces from the model's BPE vocabulary.

No per-keyword trigger threshold is set in keywords.txt on purpose: the global
automatic `keywordsThreshold` only applies to keywords that do not carry their
own `#threshold`, so adding `#0.25` to a line would override the value the app
ships with.
No AccessKey, model-training API, or network connection is required.

See ../third_party_licenses/sherpa-onnx-Apache-2.0.txt for license terms.
