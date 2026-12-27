// Copyright 2026, compose-miuix-ui contributors
// SPDX-License-Identifier: Apache-2.0

#include "libkn_api.h"
#include <napi/native_api.h>
#include <cstdint>

namespace {
// UI-thread only. Do not send napi_env or temporary napi_values to workers.
thread_local napi_env owner = nullptr;
thread_local napi_ref listener = nullptr;

void clear(void* context) {
    if (owner == context && listener) {
        napi_delete_reference(owner, listener);
        listener = nullptr;
        owner = nullptr;
    }
}

void command(int32_t action, int32_t x, int32_t y) {
    if (!owner || !listener) return;
    napi_handle_scope scope;
    if (napi_open_handle_scope(owner, &scope) != napi_ok) return;
    napi_value fn, receiver, args[3], result;
    if (napi_get_reference_value(owner, listener, &fn) == napi_ok &&
        napi_get_undefined(owner, &receiver) == napi_ok &&
        napi_create_int32(owner, action, &args[0]) == napi_ok &&
        napi_create_int32(owner, x, &args[1]) == napi_ok &&
        napi_create_int32(owner, y, &args[2]) == napi_ok) {
        napi_call_function(owner, receiver, fn, 3, args, &result);
    }
    napi_close_handle_scope(owner, scope);
}

napi_value create(napi_env env, napi_callback_info info) {
    size_t count = 1;
    napi_value callback;
    napi_valuetype type;
    clear(env);
    if (napi_get_cb_info(env, info, &count, &callback, nullptr, nullptr) != napi_ok ||
        count != 1 || napi_typeof(env, callback, &type) != napi_ok || type != napi_function ||
        napi_create_reference(env, callback, 1, &listener) != napi_ok) {
        napi_throw_type_error(env, nullptr, "Expected a window command handler");
        return nullptr;
    }
    owner = env;
    auto controller = static_cast<napi_value>(MiuixCreate(env, reinterpret_cast<void*>(&command)));
#ifdef MIUIX_TESTS
    MiuixRunTests();
#endif
    return controller;
}

napi_value update(napi_env env, napi_callback_info info) {
    size_t count = 1;
    napi_value array, value;
    uint32_t length;
    int32_t values[13];
    if (napi_get_cb_info(env, info, &count, &array, nullptr, nullptr) != napi_ok ||
        count != 1 || napi_get_array_length(env, array, &length) != napi_ok || length != 13) return nullptr;
    for (uint32_t i = 0; i < length; i++) {
        if (napi_get_element(env, array, i, &value) != napi_ok ||
            napi_get_value_int32(env, value, &values[i]) != napi_ok) return nullptr;
    }
    MiuixWindowUpdate(values);
    return nullptr;
}

napi_value brand(napi_env env, napi_callback_info info) {
    size_t count = 1;
    napi_value arg;
    int32_t rgb;
    if (napi_get_cb_info(env, info, &count, &arg, nullptr, nullptr) == napi_ok &&
        count == 1 && napi_get_value_int32(env, arg, &rgb) == napi_ok) MiuixBrand(rgb);
    return nullptr;
}

napi_value tilt(napi_env env, napi_callback_info info) {
    size_t count = 3;
    napi_value args[3];
    double xyz[3];
    if (napi_get_cb_info(env, info, &count, args, nullptr, nullptr) != napi_ok || count != 3) return nullptr;
    for (int i = 0; i < 3; ++i) {
        if (napi_get_value_double(env, args[i], &xyz[i]) != napi_ok) return nullptr;
    }
    MiuixGravity(xyz[0], xyz[1], xyz[2]);
    return nullptr;
}

napi_value back(napi_env env, napi_callback_info) {
    napi_value result;
    napi_get_boolean(env, MiuixBack() != 0, &result);
    return result;
}

napi_value release(napi_env env, napi_callback_info) {
    clear(env);
    return nullptr;
}

napi_value init(napi_env env, napi_value exports) {
    androidx_compose_ui_arkui_init(env, exports);
    napi_add_env_cleanup_hook(env, clear, env);
    const napi_property_descriptor methods[] = {
        {"create", nullptr, create, nullptr, nullptr, nullptr, napi_default, nullptr},
        {"update", nullptr, update, nullptr, nullptr, nullptr, napi_default, nullptr},
        {"brand", nullptr, brand, nullptr, nullptr, nullptr, napi_default, nullptr},
        {"tilt", nullptr, tilt, nullptr, nullptr, nullptr, napi_default, nullptr},
        {"back", nullptr, back, nullptr, nullptr, nullptr, napi_default, nullptr},
        {"release", nullptr, release, nullptr, nullptr, nullptr, napi_default, nullptr},
    };
    napi_define_properties(env, exports, sizeof(methods) / sizeof(methods[0]), methods);
    return exports;
}
napi_module module = {1, 0, nullptr, init, "entry", nullptr, {nullptr}};
}

extern "C" __attribute__((constructor)) void registerEntry() {
    napi_module_register(&module);
}
