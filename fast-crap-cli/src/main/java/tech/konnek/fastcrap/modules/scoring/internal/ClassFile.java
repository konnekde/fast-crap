package tech.konnek.fastcrap.modules.scoring.internal;

import org.objectweb.asm.tree.ClassNode;

record ClassFile(String location, String name, byte[] bytes, ClassNode node) {
}
