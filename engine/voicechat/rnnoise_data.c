/* See rnnoise_data.h. linear_init checks these sizes against the weights, so another model is refused. */
#include <stddef.h>

#include "rnnoise_data.h"

#define GRU_LAYER(name) \
    if (linear_init(&model->name##_input, arrays, #name "_input_bias", #name "_input_subias", \
            #name "_input_weights_int8", #name "_input_weights_float", #name "_input_weights_idx", \
            NULL, #name "_input_scale", 384, 1152)) return 1; \
    if (linear_init(&model->name##_recurrent, arrays, #name "_recurrent_bias", #name "_recurrent_subias", \
            #name "_recurrent_weights_int8", #name "_recurrent_weights_float", #name "_recurrent_weights_idx", \
            #name "_recurrent_weights_diag", #name "_recurrent_scale", 384, 1152)) return 1;

int init_rnnoise(RNNoise *model, const WeightArray *arrays) {
    if (linear_init(&model->conv1, arrays, "conv1_bias", NULL, NULL, "conv1_weights_float",
            NULL, NULL, NULL, 195, 128)) return 1;
    if (linear_init(&model->conv2, arrays, "conv2_bias", "conv2_subias", "conv2_weights_int8", "conv2_weights_float",
            NULL, NULL, "conv2_scale", 384, 384)) return 1;
    GRU_LAYER(gru1)
    GRU_LAYER(gru2)
    GRU_LAYER(gru3)
    if (linear_init(&model->dense_out, arrays, "dense_out_bias", NULL, NULL, "dense_out_weights_float",
            NULL, NULL, NULL, 384, 32)) return 1;
    if (linear_init(&model->vad_dense, arrays, "vad_dense_bias", NULL, NULL, "vad_dense_weights_float",
            NULL, NULL, NULL, 384, 1)) return 1;
    return 0;
}
